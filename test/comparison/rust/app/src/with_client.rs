//! λORM with its client: the query of λORM, as it is in the case, read into structs
use std::sync::atomic::{AtomicU64, Ordering};

use async_trait::async_trait;
use chrono::{DateTime, Utc};
use lambdaorm_gateway::{Client, Options};
use serde::Deserialize;
use serde::de::DeserializeOwned;
use serde_json::json;

use crate::{Failure, Found, Query, Reader};

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Region {
    region_key: i32,
    name: String,
    remark: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Nation {
    nation_key: i32,
    name: String,
    region_key: i32,
    remark: Option<String>,
    region: Region,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Part {
    part_key: i32,
    name: String,
    mfgr: String,
    brand: String,
    r#type: String,
    part_size: i32,
    container: String,
    retail_price: f64,
    remark: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Supplier {
    supp_key: i32,
    name: String,
    address: String,
    nation_key: i32,
    phone: String,
    acct_bal: f64,
    remark: String,
    nation: Option<Nation>,
    #[serde(default)]
    line_items: Vec<LineItem>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Customer {
    cust_key: i32,
    name: String,
    address: String,
    nation_key: i32,
    phone: String,
    acct_bal: f64,
    mkt_segment: String,
    remark: String,
    nation: Option<Nation>,
    #[serde(default)]
    orders: Vec<Order>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Order {
    order_key: i32,
    cust_key: i32,
    order_status: String,
    total_price: f64,
    order_date: DateTime<Utc>,
    order_priority: String,
    clerk: String,
    ship_priority: i32,
    remark: String,
    customer: Option<Customer>,
    #[serde(default)]
    line_items: Vec<LineItem>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LineItem {
    order_key: i32,
    part_key: i32,
    supp_key: i32,
    line_number: i32,
    quantity: f64,
    extended_price: f64,
    discount: f64,
    tax: f64,
    return_flag: String,
    line_status: String,
    ship_date: DateTime<Utc>,
    commit_date: DateTime<Utc>,
    receipt_date: DateTime<Utc>,
    ship_instruct: String,
    ship_mode: String,
    remark: String,
    order: Option<Box<Order>>,
    part: Option<Box<Part>>,
    supplier: Option<Box<Supplier>>,
}

// the rows that are not entities
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LinePrice {
    order_key: i32,
    line_number: i32,
    extended_price: f64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LineDetail {
    order_key: i32,
    line_number: i32,
    order_date: DateTime<Utc>,
    customer: String,
    nation: String,
    part: String,
    supplier: String,
    extended_price: f64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TopOrder {
    order_key: i32,
    order_date: DateTime<Utc>,
    ship_priority: i32,
    revenue: f64,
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

#[derive(Deserialize)]
struct NationTotal {
    name: String,
    lines: i64,
    total: f64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct CustomerTotal {
    cust_key: i32,
    orders: i64,
    total: f64,
}

#[derive(Deserialize)]
struct StatusTotal {
    status: String,
    orders: i64,
    total: f64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct PartLine {
    line_number: i32,
    part: String,
    quantity: f64,
    extended_price: f64,
}

// a relation to one is an Option, because not every query brings it: without it the value is another, and the case is wrong
fn region(nation: &Option<Nation>) -> f64 {
    nation.as_ref().map_or(f64::NAN, |n| f64::from(n.region.region_key))
}
fn customer(order: &Order) -> f64 {
    order.customer.as_ref().map_or(f64::NAN, |c| c.acct_bal)
}
fn lines(order: &Order) -> f64 {
    order.line_items.iter().map(|l| l.extended_price).sum()
}
fn part(line: &LineItem) -> f64 {
    line.part.as_ref().map_or(f64::NAN, |p| p.retail_price)
}
fn supplier(line: &LineItem) -> f64 {
    line.supplier.as_ref().map_or(f64::NAN, |s| s.acct_bal)
}
/// The order of a line, its customer and the region
fn order(line: &LineItem) -> f64 {
    line.order.as_ref().map_or(f64::NAN, |o| {
        o.total_price + o.customer.as_ref().map_or(f64::NAN, |c| c.acct_bal + region(&c.nation))
    })
}

pub struct ClientReader {
    client: Client,
    requests: AtomicU64,
}

impl ClientReader {
    pub async fn open() -> Result<ClientReader, Failure> {
        let url = format!("{}?timeout=600000", std::env::var("DATA_GATEWAY_URL")?);
        let client = Client::connect(&url, Options::new().api_key(&std::env::var("DATA_GATEWAY_API_KEY")?)).await?;
        Ok(ClientReader { client, requests: AtomicU64::new(0) })
    }

    async fn rows<T: DeserializeOwned>(&self, query: &Query, key: Option<i32>, value: impl Fn(&T) -> f64) -> Result<Found, Failure> {
        let mut data = if query.data.is_object() { query.data.clone() } else { json!({}) };
        if let Some(key) = key {
            data["key"] = key.into();
        }
        let rows: Vec<T> = self.client.execute_as(&query.query, &data, None).await?;
        Ok(Found::of(&rows, value))
    }

    async fn stream(&self, query: &Query) -> Result<Found, Failure> {
        let mut all = Found::default();
        let mut stream = self.client.stream(&query.query, &json!({}), None).await?;
        while let Some(rows) = stream.next_batch_as::<LineItem>().await? {
            all.add(Found::of(&rows, |l| l.extended_price));
        }
        Ok(all)
    }
}

#[async_trait]
impl Reader for ClientReader {
    async fn read(&self, q: &Query, key: Option<i32>) -> Result<Found, Failure> {
        self.requests.fetch_add(1, Ordering::Relaxed);
        match q.shape.as_str() {
            "stream" => self.stream(q).await,
            "line" => self.rows(q, key, |l: &LineItem| l.extended_price).await,
            "price" => self.rows(q, key, |l: &LinePrice| l.extended_price).await,
            "find" | "order" => self.rows(q, key, |o: &Order| o.total_price).await,
            "orderCustomer" => self.rows(q, key, |o: &Order| o.total_price + customer(o)).await,
            "orderLines" => self.rows(q, key, |o: &Order| o.total_price + lines(o)).await,
            "orderFull" => self.rows(q, key, |o: &Order| o.total_price + customer(o) + lines(o)).await,
            "chain" => {
                self.rows(q, key, |l: &LineItem| {
                    l.extended_price + order(l) + part(l) + supplier(l) + l.supplier.as_ref().map_or(f64::NAN, |s| region(&s.nation))
                })
                .await
            }
            "tree" => {
                let line = |l: &LineItem| l.extended_price + part(l) + supplier(l);
                let order = |o: &Order| o.total_price + o.line_items.iter().map(line).sum::<f64>();
                self.rows(q, key, |c: &Customer| c.acct_bal + region(&c.nation) + c.orders.iter().map(order).sum::<f64>()).await
            }
            "deep" => {
                let line = |l: &LineItem| l.extended_price + part(l) + order(l);
                self.rows(q, key, |s: &Supplier| s.acct_bal + s.line_items.iter().map(line).sum::<f64>()).await
            }
            "detail" => self.rows(q, key, |l: &LineDetail| l.extended_price).await,
            "top" => self.rows(q, key, |t: &TopOrder| t.revenue).await,
            "pricing" => self.rows(q, key, |p: &Pricing| p.sum_charge).await,
            "nation" => self.rows(q, key, |n: &NationTotal| n.total + n.lines as f64).await,
            "customerTotal" => self.rows(q, key, |c: &CustomerTotal| c.total + c.orders as f64).await,
            "status" => self.rows(q, key, |s: &StatusTotal| s.total + s.orders as f64).await,
            "partLine" => self.rows(q, key, |l: &PartLine| l.extended_price).await,
            shape => Err(format!("no shape {shape}").into()),
        }
    }

    fn trips(&self) -> u64 {
        self.requests.load(Ordering::Relaxed)
    }
}
