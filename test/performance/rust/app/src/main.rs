//! Runs one query of raw/cases.json (the variable CASE): each execution reads its rows into structs, and writes its time,
//! its rows and a checksum. The last line has the memory and the CPU of the whole process.
#![allow(dead_code)] // the rows are read whole, as a program would, though the checksum uses only some fields
use std::fs::OpenOptions;
use std::io::Write;
use std::time::Instant;

use jiff::Timestamp;
use lambdaorm_gateway::{Client, Error, Options};
use serde::Deserialize;
use serde::de::DeserializeOwned;
use serde_json::{Value, json};

const RAW: &str = "/results/raw";
type Failure = Box<dyn std::error::Error>;

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LineItem {
    order_key: i64,
    part_key: i64,
    supp_key: i64,
    line_number: i64,
    quantity: f64,
    extended_price: f64,
    discount: f64,
    tax: f64,
    return_flag: String,
    line_status: String,
    ship_date: Timestamp,
    commit_date: Timestamp,
    receipt_date: Timestamp,
    ship_instruct: String,
    ship_mode: String,
    remark: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LinePrice {
    order_key: i64,
    line_number: i64,
    extended_price: f64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Customer {
    cust_key: i64,
    name: String,
    address: String,
    nation_key: i64,
    phone: String,
    acct_bal: f64,
    mkt_segment: String,
    remark: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Order {
    order_key: i64,
    cust_key: i64,
    order_status: String,
    total_price: f64,
    order_date: Timestamp,
    order_priority: String,
    clerk: String,
    ship_priority: i64,
    remark: String,
    customer: Customer,
    line_items: Vec<LineItem>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Pricing {
    return_flag: String,
    line_status: String,
    sum_qty: f64,
    sum_base: f64,
    sum_disc: f64,
    sum_charge: f64,
    avg_qty: f64,
    avg_price: f64,
    avg_disc: f64,
    orders: i64,
}

trait Row: DeserializeOwned {
    fn value(&self) -> f64;
}
impl Row for LineItem {
    fn value(&self) -> f64 {
        self.extended_price
    }
}
impl Row for LinePrice {
    fn value(&self) -> f64 {
        self.extended_price
    }
}
impl Row for Pricing {
    fn value(&self) -> f64 {
        self.sum_charge
    }
}
impl Row for Order {
    fn value(&self) -> f64 {
        self.customer.acct_bal + self.line_items.iter().map(|l| l.extended_price).sum::<f64>()
    }
}

#[derive(Default)]
struct Read {
    first: Option<f64>,
    rows: usize,
    checksum: f64,
}

fn millis(start: Instant) -> f64 {
    start.elapsed().as_secs_f64() * 1000.0
}

impl Read {
    fn take<T: Row>(&mut self, rows: &[T], start: Instant) {
        self.first.get_or_insert_with(|| millis(start));
        self.rows += rows.len();
        self.checksum += rows.iter().map(Row::value).sum::<f64>();
    }
}

async fn read<T: Row>(client: &Client, case: &Value, start: Instant) -> Result<Read, Error> {
    let query = case["query"].as_str().unwrap_or_default();
    let mut read = Read::default();
    if case["operation"] == "stream" {
        let mut stream = client.stream(query, &case["data"], None).await?;
        while let Some(rows) = stream.next_batch_as::<T>().await? {
            read.take(&rows, start);
        }
    } else {
        let rows: Vec<T> = client.execute_as(query, &case["data"], None).await?;
        read.take(&rows, start);
    }
    Ok(read)
}

async fn execute(client: &Client, case: &Value) -> Value {
    let start = Instant::now();
    let result = match case["shape"].as_str() {
        Some("flat") => read::<LineItem>(client, case, start).await,
        Some("narrow") => read::<LinePrice>(client, case, start).await,
        Some("nested") => read::<Order>(client, case, start).await,
        _ => read::<Pricing>(client, case, start).await,
    };
    let ms = millis(start);
    match result {
        Ok(r) => json!({ "ms": ms, "firstMs": r.first, "rows": r.rows, "checksum": r.checksum, "error": null }),
        Err(e) => json!({ "ms": ms, "firstMs": null, "rows": 0, "checksum": 0,
            "error": { "code": e.code.as_str(), "message": e.to_string() } }),
    }
}

/// The number that follows a word in a file of the system
fn number(path: &str, word: &str) -> Result<f64, Failure> {
    let text = std::fs::read_to_string(path)?;
    let mut words = text.split_whitespace().skip_while(|w| *w != word);
    Ok(words.nth(1).ok_or("no value")?.parse()?)
}

#[tokio::main]
async fn main() -> Result<(), Failure> {
    let id = std::env::var("CASE")?;
    let cases: Vec<Value> = serde_json::from_str(&std::fs::read_to_string(format!("{RAW}/cases.json"))?)?;
    let case = cases.into_iter().find(|c| c["id"] == id.as_str()).ok_or("the case is not there")?;
    let url = format!("{}?timeout=600000", std::env::var("DATA_GATEWAY_URL")?);
    let client = Client::connect(&url, Options::new().api_key(&std::env::var("DATA_GATEWAY_API_KEY")?)).await?;
    let mut file = OpenOptions::new().append(true).create(true).open(format!("{RAW}/results.jsonl"))?;

    let start = Instant::now();
    let mut line = execute(&client, &case).await; // the warm-up
    for run in 1..=case["repeat"].as_u64().unwrap_or(1) {
        if line["error"].is_null() {
            line = execute(&client, &case).await;
        }
        line["id"] = id.as_str().into();
        line["run"] = run.into();
        writeln!(file, "{line}")?;
        if !line["error"].is_null() {
            break;
        }
    }
    let end = json!({ "id": id, "end": true, "workMs": millis(start),
        "peakKb": number("/proc/self/status", "VmHWM:")?,
        "cpuMs": number("/sys/fs/cgroup/cpu.stat", "usage_usec")? / 1000.0 });
    writeln!(file, "{end}")?;
    client.close().await;
    Ok(())
}
