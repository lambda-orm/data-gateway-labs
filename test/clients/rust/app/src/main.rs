//! Runs the cases of raw/cases.json with the client of Rust: one line of results.jsonl per execution. It does not
//! decide whether a result is right: that is the step report.
use std::fs::File;
use std::io::Write;
use std::time::Instant;

use lambdaorm_gateway::{Client, Error, Options, QueryOptions};
use serde_json::{Value, json};

const RAW: &str = "/results/raw";
type Failure = Box<dyn std::error::Error>;

async fn call(client: &Client, step: &Value) -> Result<Value, Error> {
    let query = step["query"].as_str().unwrap_or_default();
    let data = &step["data"];
    match step["operation"].as_str() {
        Some("executeScript") => client.execute_script(query, data, None).await,
        Some("stream") => {
            let size = step["options"]["batchSize"].as_u64().and_then(|n| u32::try_from(n).ok());
            let options = QueryOptions { batch_size: size, ..QueryOptions::default() };
            let mut stream = client.stream(query, data, Some(&options)).await?;
            let mut rows = Vec::new();
            while let Some(batch) = stream.next_batch().await? {
                rows.extend(batch);
            }
            Ok(Value::Array(rows))
        }
        _ => client.execute(query, data, None).await,
    }
}

async fn execute(client: &Client, step: &Value) -> Value {
    let start = Instant::now();
    let result = call(client, step).await;
    let ms = (start.elapsed().as_secs_f64() * 100_000.0).round() / 100.0;
    match result {
        Ok(result) => json!({ "ms": ms, "rows": result.as_array().map(Vec::len), "result": result, "error": null }),
        Err(error) => json!({ "ms": ms, "rows": null, "result": null,
            "error": { "code": error.code.as_str(), "message": error.to_string() } }),
    }
}

fn write(file: &mut File, id: &Value, step: &str, run: usize, line: &Value) -> Result<(), Failure> {
    let mut line = line.clone();
    line["id"] = id.clone();
    line["step"] = step.into();
    line["run"] = run.into();
    writeln!(file, "{line}")?;
    Ok(())
}

async fn steps(client: &Client, file: &mut File, case: &Value, name: &str) -> Result<bool, Failure> {
    let mut ok = true;
    for (i, step) in case[name].as_array().into_iter().flatten().enumerate() {
        let mut line = execute(client, step).await;
        ok = ok && line["error"].is_null();
        if name == "setup" {
            line["result"] = Value::Null;
        }
        write(file, &case["id"], name, i + 1, &line)?;
    }
    Ok(ok)
}

#[tokio::main]
async fn main() -> Result<(), Failure> {
    let cases: Vec<Value> = serde_json::from_str(&std::fs::read_to_string(format!("{RAW}/cases.json"))?)?;
    let url = format!("{}?timeout=60000", std::env::var("DATA_GATEWAY_URL")?);
    let client = Client::connect(&url, Options::new().api_key(&std::env::var("DATA_GATEWAY_API_KEY")?)).await?;
    let mut file = File::create(format!("{RAW}/results.jsonl"))?;
    for (n, case) in cases.iter().enumerate() {
        if steps(&client, &mut file, case, "setup").await? {
            let repeat = usize::try_from(case["repeat"].as_u64().unwrap_or(1))?;
            // the warm-up doesn't count, unless it fails: then the case is not repeated
            let mut line = if repeat > 1 { execute(&client, case).await } else { Value::Null };
            for run in 1..=repeat {
                if line["error"].is_null() {
                    line = execute(&client, case).await;
                }
                write(&mut file, &case["id"], "run", run, &line)?;
                if !line["error"].is_null() {
                    break;
                }
            }
            steps(&client, &mut file, case, "verify").await?;
        }
        steps(&client, &mut file, case, "cleanup").await?;
        println!("[{}/{}] {}", n + 1, cases.len(), case["id"].as_str().unwrap_or_default());
    }
    client.close().await;
    Ok(())
}
