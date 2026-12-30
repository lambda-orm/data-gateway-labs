//! Runs one case of raw/cases.json (the variable CASE) with its variant: client, diesel or seaorm, or lambdaorm
//! (λORM without the gateway, of ../rust-direct).
//! The same steps as the programs of the other languages: a warm-up, the executions, and a line of JSON for each one.
#![allow(dead_code)] // the rows are read whole, as a program would, though the checksum uses only some fields
#![recursion_limit = "256"]
mod with_client;
mod with_diesel;
mod with_orm;
mod with_seaorm;

use std::io::Write;
use std::sync::Arc;
use std::time::{Duration, Instant};

use async_trait::async_trait;
use rust_decimal::Decimal;
use rust_decimal::prelude::ToPrimitive;
use serde::Deserialize;
use serde_json::{Value, json};

pub type Failure = Box<dyn std::error::Error + Send + Sync>;

const RAW: &str = "/results/raw";
// the connections and the plans need executions before the times are the ones of a program that is already running
const WARM_RUNS: u32 = 5;
const WARM: Duration = Duration::from_secs(5);
const WARM_MOST: Duration = Duration::from_secs(20);

/// A case, or an operation of the concurrent ones
#[derive(Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Query {
    pub id: String,
    pub shape: String,
    pub query: String,
    pub data: Value,
    pub size: u64,
    pub key: String,
    pub keys: i32,
    pub repeat: u32,
    pub threads: usize,
    pub warm_seconds: u64,
    pub seconds: u64,
    pub operations: Vec<Query>,
    pub variant: String,
}

impl Query {
    pub fn text(&self, name: &str) -> &str {
        self.data[name].as_str().unwrap_or_default()
    }
    pub fn has(&self, name: &str) -> bool {
        self.data.get(name).is_some()
    }
    pub fn number(&self, name: &str) -> i32 {
        self.data[name].as_i64().unwrap_or_default() as i32
    }
    pub fn day(&self, name: &str) -> chrono::NaiveDate {
        self.text(name).parse().unwrap_or_default()
    }
}

/// What a query returned: its rows, and the total of their values
#[derive(Clone, Copy, Default)]
pub struct Found {
    pub rows: usize,
    pub checksum: f64,
}

impl Found {
    pub fn of<T>(rows: &[T], value: impl Fn(&T) -> f64) -> Found {
        Found { rows: rows.len(), checksum: rows.iter().map(value).sum() }
    }
    pub fn add(&mut self, other: Found) {
        self.rows += other.rows;
        self.checksum += other.checksum;
    }
}

pub fn f(value: Decimal) -> f64 {
    value.to_f64().unwrap_or(f64::NAN)
}

/// A variant
#[async_trait]
pub trait Reader: Send + Sync {
    async fn read(&self, query: &Query, key: Option<i32>) -> Result<Found, Failure>;
    fn trips(&self) -> u64;
}

fn write(id: &str, mut line: Value) -> Result<(), Failure> {
    line["id"] = id.into();
    let mut file = std::fs::OpenOptions::new().append(true).create(true).open(format!("{RAW}/results.jsonl"))?;
    Ok(writeln!(file, "{line}")?)
}

/// The number that follows a word in a file of the system
fn number(path: &str, word: &str) -> Result<f64, Failure> {
    let text = std::fs::read_to_string(path)?;
    let mut words = text.split_whitespace().skip_while(|w| *w != word);
    Ok(words.nth(1).ok_or("no value")?.parse()?)
}

/// The CPU that the container has used, in milliseconds
fn cpu() -> Result<f64, Failure> {
    Ok(number("/sys/fs/cgroup/cpu.stat", "usage_usec")? / 1000.0)
}

fn millis(start: Instant) -> f64 {
    start.elapsed().as_secs_f64() * 1000.0
}

/// The nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71…
fn order_key(n: i32) -> i32 {
    n / 8 * 32 + n % 8
}

fn at(sorted: &[f64], p: f64) -> f64 {
    let n = (sorted.len() as f64 * p).ceil() as usize;
    sorted.get(n.max(1) - 1).copied().unwrap_or(0.0)
}

fn end(case: &Query, start: Instant, executions: usize, cpu_each: f64, trips: f64) -> Result<(), Failure> {
    write(&case.id, json!({ "end": true, "workMs": millis(start), "executions": executions, "cpuEachMs": cpu_each, "trips": trips,
        "peakKb": number("/proc/self/status", "VmHWM:")?, "cpuMs": cpu()? }))
}

async fn execute(reader: &dyn Reader, case: &Query) -> Result<Found, Failure> {
    if case.keys == 0 {
        return reader.read(case, None).await;
    }
    let mut all = Found::default();
    for i in 1..=case.keys {
        all.add(reader.read(case, Some(order_key(i))).await?);
    }
    Ok(all)
}

async fn timed(reader: &dyn Reader, case: &Query, quick: bool) -> Result<(), Failure> {
    let (start, repeat) = (Instant::now(), if quick { 1 } else { case.repeat });
    let mut executions = 0;
    while executions < 1 || (!quick && start.elapsed() < WARM_MOST && (executions < WARM_RUNS || start.elapsed() < WARM)) {
        execute(reader, case).await?;
        executions += 1;
    }
    let (used, trips) = (cpu()?, reader.trips());
    for run in 1..=repeat {
        let begin = Instant::now();
        let found = execute(reader, case).await?;
        let ms = millis(begin);
        write(&case.id, json!({ "run": run, "error": null, "ms": ms, "firstMs": ms, "rows": found.rows, "checksum": found.checksum }))?;
    }
    end(case, start, (executions + repeat) as usize, (cpu()? - used) / repeat as f64, (reader.trips() - trips) as f64 / repeat as f64)
}

struct Call {
    operation: usize,
    key: i32,
    expected: f64,
}

#[derive(Default)]
struct Loaded {
    times: Vec<f64>,
    wrong: u32,
    failed: u32,
    error: Option<String>,
    ms: f64,
}

async fn load(reader: &Arc<dyn Reader>, case: &Arc<Query>, seconds: u64, calls: &Arc<Vec<Call>>) -> Result<Loaded, Failure> {
    let start = Instant::now();
    let callers: Vec<_> = (0..case.threads)
        .map(|t| {
            let (reader, case, calls) = (reader.clone(), case.clone(), calls.clone());
            tokio::spawn(async move {
                let mut own = Loaded::default();
                // each caller begins at another call. 7 and the calls have no common divisor
                let mut i = t * calls.len() / case.threads;
                while start.elapsed().as_secs() < seconds {
                    let call = &calls[i * 7 % calls.len()];
                    let begin = Instant::now();
                    match reader.read(&case.operations[call.operation], Some(call.key)).await {
                        Ok(found) if (found.checksum - call.expected).abs() > 1e-6 * call.expected.abs().max(1.0) => own.wrong += 1,
                        Ok(_) => (),
                        Err(error) => {
                            own.failed += 1;
                            own.error = Some(error.to_string());
                        }
                    }
                    own.times.push(millis(begin));
                    i += 1;
                }
                own
            })
        })
        .collect();
    let mut all = Loaded::default();
    for caller in callers {
        let own = caller.await?;
        all.times.extend(own.times);
        all.wrong += own.wrong;
        all.failed += own.failed;
        all.error = own.error.or(all.error);
    }
    all.ms = millis(start);
    Ok(all)
}

async fn concurrent(reader: Arc<dyn Reader>, case: Arc<Query>, quick: bool) -> Result<(), Failure> {
    let start = Instant::now();
    let (mut calls, mut total) = (Vec::new(), Found::default());
    for i in 1..=case.keys {
        for (operation, query) in case.operations.iter().enumerate() {
            // each call once: their total is compared with the one of DuckDB, and each later call with its own
            let key = if query.key == "order" { order_key(i) } else { 3 * (i - 1) + 1 };
            let found = reader.read(query, Some(key)).await?;
            total.add(found);
            calls.push(Call { operation, key, expected: found.checksum });
        }
    }
    let calls = Arc::new(calls);
    let warm = load(&reader, &case, if quick { 1 } else { case.warm_seconds }, &calls).await?.times.len();
    let (used, trips) = (cpu()?, reader.trips());
    let mut found = load(&reader, &case, if quick { 1 } else { case.seconds }, &calls).await?;
    let (spent, count) = (cpu()? - used, found.times.len());
    found.times.sort_by(f64::total_cmp);
    let p50 = at(&found.times, 0.5);
    let error = found.error.map(|message| json!({ "code": "failed", "message": message }));
    write(&case.id, json!({ "run": 1, "error": error, "ms": p50, "firstMs": p50, "rows": total.rows, "checksum": total.checksum, "calls": count,
        "callsPerSecond": count as f64 / found.ms * 1000.0, "wrong": found.wrong, "failed": found.failed, "p50": p50,
        "p95": at(&found.times, 0.95), "p99": at(&found.times, 0.99), "programCores": spent / found.ms }))?;
    end(&case, start, calls.len() + warm + count, spent / count as f64, (reader.trips() - trips) as f64 / count as f64)
}

async fn run(case: Query) -> Result<(), Failure> {
    let quick = std::env::var("QUICK").is_ok_and(|q| q == "1");
    let reader: Arc<dyn Reader> = match case.variant.as_str() {
        "client" => Arc::new(with_client::ClientReader::open().await?),
        "lambdaorm" => Arc::new(with_orm::OrmReader::open()?),
        "diesel" => Arc::new(with_diesel::DieselReader::open()?),
        _ => Arc::new(with_seaorm::SeaReader::open().await?),
    };
    // in a task, as a server runs it: the main thread of tokio is not one of its workers
    tokio::spawn(async move {
        if case.threads > 0 { concurrent(reader, Arc::new(case), quick).await } else { timed(&*reader, &case, quick).await }
    })
    .await?
}

#[tokio::main]
async fn main() -> Result<(), Failure> {
    let id = std::env::var("CASE")?;
    let cases: Vec<Query> = serde_json::from_str(&std::fs::read_to_string(format!("{RAW}/cases.json"))?)?;
    let case = cases.into_iter().find(|c| c.id == id).ok_or("the case is not there")?;
    if let Err(error) = run(case).await {
        write(&id, json!({ "run": 1, "ms": 0, "error": { "code": "failed", "message": error.to_string() } }))?;
    }
    Ok(())
}
