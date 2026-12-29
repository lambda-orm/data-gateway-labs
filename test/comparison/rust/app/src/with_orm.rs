//! λORM inside the program, as a library: the query of λORM, as it is in the case, without the gateway nor HTTP.
//! λORM gives its own values, and here they become structs, as the ones that Diesel gives
use std::collections::HashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

use async_trait::async_trait;
use h3lp::Value;
use jiff::Timestamp;
use jiff::tz::TimeZone;
use lambdaorm::{Orm, QueryOptions, QueryPlan};
use serde_json::json;

use crate::{Failure, Found, Query, Reader};

/// What a field takes from a value of λORM
trait Read: Sized {
    fn read(value: Option<&Value>) -> Result<Self, Failure>;
}

fn wrong<T>(wanted: &str, value: Option<&Value>) -> Result<T, Failure> {
    Err(format!("not {wanted}: {value:?}").into())
}

impl Read for i64 {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        value.and_then(Value::as_i64).map_or_else(|| wrong("an integer", value), Ok)
    }
}
impl Read for i32 {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        Ok(i64::read(value)?.try_into()?)
    }
}
impl Read for f64 {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        value.and_then(Value::as_f64).map_or_else(|| wrong("a number", value), Ok)
    }
}
impl Read for String {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        value.and_then(Value::as_str).map_or_else(|| wrong("a text", value), |text| Ok(text.to_owned()))
    }
}
impl Read for Timestamp {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        match value {
            Some(Value::DateTime(time)) => Ok(*time),
            Some(Value::Date(day)) => Ok(day.to_zoned(TimeZone::UTC)?.timestamp()),
            _ => wrong("a date", value),
        }
    }
}
impl<T: Read> Read for Option<T> {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        value.filter(|v| !v.is_null()).map(|v| T::read(Some(v))).transpose()
    }
}
impl<T: Read> Read for Box<T> {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        T::read(value).map(Box::new)
    }
}
impl<T: Read> Read for Vec<T> {
    fn read(value: Option<&Value>) -> Result<Self, Failure> {
        value.and_then(Value::as_list).unwrap_or_default().iter().map(|v| T::read(Some(v))).collect()
    }
}

macro_rules! rows {
    ($($name:ident { $($field:ident: $type:ty = $property:literal,)* })*) => {$(
        struct $name { $($field: $type,)* }
        impl Read for $name {
            fn read(value: Option<&Value>) -> Result<Self, Failure> {
                let Some(row) = value.and_then(Value::as_object) else { return wrong(stringify!($name), value) };
                Ok($name { $($field: <$type>::read(row.get($property))?,)* })
            }
        }
    )*};
}

rows! {
    Region { region_key: i32 = "regionKey", name: String = "name", remark: Option<String> = "remark", }
    Nation {
        nation_key: i32 = "nationKey", name: String = "name", region_key: i32 = "regionKey", remark: Option<String> = "remark",
        region: Region = "region",
    }
    Part {
        part_key: i32 = "partKey", name: String = "name", mfgr: String = "mfgr", brand: String = "brand", kind: String = "type",
        part_size: i32 = "partSize", container: String = "container", retail_price: f64 = "retailPrice", remark: String = "remark",
    }
    Supplier {
        supp_key: i32 = "suppKey", name: String = "name", address: String = "address", nation_key: i32 = "nationKey",
        phone: String = "phone", acct_bal: f64 = "acctBal", remark: String = "remark",
        nation: Option<Nation> = "nation", line_items: Vec<LineItem> = "lineItems",
    }
    Customer {
        cust_key: i32 = "custKey", name: String = "name", address: String = "address", nation_key: i32 = "nationKey",
        phone: String = "phone", acct_bal: f64 = "acctBal", mkt_segment: String = "mktSegment", remark: String = "remark",
        nation: Option<Nation> = "nation", orders: Vec<Order> = "orders",
    }
    Order {
        order_key: i32 = "orderKey", cust_key: i32 = "custKey", order_status: String = "orderStatus", total_price: f64 = "totalPrice",
        order_date: Timestamp = "orderDate", order_priority: String = "orderPriority", clerk: String = "clerk",
        ship_priority: i32 = "shipPriority", remark: String = "remark",
        customer: Option<Customer> = "customer", line_items: Vec<LineItem> = "lineItems",
    }
    LineItem {
        order_key: i32 = "orderKey", part_key: i32 = "partKey", supp_key: i32 = "suppKey", line_number: i32 = "lineNumber",
        quantity: f64 = "quantity", extended_price: f64 = "extendedPrice", discount: f64 = "discount", tax: f64 = "tax",
        return_flag: String = "returnFlag", line_status: String = "lineStatus", ship_date: Timestamp = "shipDate",
        commit_date: Timestamp = "commitDate", receipt_date: Timestamp = "receiptDate", ship_instruct: String = "shipInstruct",
        ship_mode: String = "shipMode", remark: String = "remark",
        order: Option<Box<Order>> = "order", part: Option<Box<Part>> = "part", supplier: Option<Box<Supplier>> = "supplier",
    }
    // the rows that are not entities
    LinePrice { order_key: i32 = "orderKey", line_number: i32 = "lineNumber", extended_price: f64 = "extendedPrice", }
    LineDetail {
        order_key: i32 = "orderKey", line_number: i32 = "lineNumber", order_date: Timestamp = "orderDate", customer: String = "customer",
        nation: String = "nation", part: String = "part", supplier: String = "supplier", extended_price: f64 = "extendedPrice",
    }
    TopOrder {
        order_key: i32 = "orderKey", order_date: Timestamp = "orderDate", ship_priority: i32 = "shipPriority", revenue: f64 = "revenue",
    }
    Pricing {
        return_flag: String = "returnFlag", line_status: String = "lineStatus", sum_qty: f64 = "sumQty", sum_base: f64 = "sumBase",
        sum_disc: f64 = "sumDisc", sum_charge: f64 = "sumCharge", avg_qty: f64 = "avgQty", avg_price: f64 = "avgPrice",
        avg_disc: f64 = "avgDisc", orders: i64 = "orders",
    }
    NationTotal { name: String = "name", lines: i64 = "lines", total: f64 = "total", }
    CustomerTotal { cust_key: i32 = "custKey", orders: i64 = "orders", total: f64 = "total", }
    StatusTotal { status: String = "status", orders: i64 = "orders", total: f64 = "total", }
    PartLine { line_number: i32 = "lineNumber", part: String = "part", quantity: f64 = "quantity", extended_price: f64 = "extendedPrice", }
}

// without its relation the value is another, and the case is wrong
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

/// The statements of a plan: one of the query and one of each include
fn statements(plan: &QueryPlan) -> u64 {
    1 + plan.children.iter().flatten().map(statements).sum::<u64>()
}

pub struct OrmReader {
    orm: Orm,
    options: QueryOptions,
    planned: Mutex<HashMap<String, Arc<AtomicU64>>>,
}

impl OrmReader {
    pub fn open() -> Result<OrmReader, Failure> {
        let mut orm = Orm::new();
        // the same model as the one of the gateway, with its pool of 10 connections
        orm.init(&std::env::var("LAMBDAORM_SCHEMA")?)?;
        Ok(OrmReader { orm, options: QueryOptions::stage("default"), planned: Mutex::default() })
    }

    async fn rows<T: Read>(&self, query: &Query, key: Option<i32>, value: impl Fn(&T) -> f64) -> Result<Found, Failure> {
        let mut data = if query.data.is_object() { query.data.clone() } else { json!({}) };
        if let Some(key) = key {
            data["key"] = key.into();
        }
        let found = self.orm.execute(&query.query, serde_json::from_value(data)?, &self.options).await?;
        let rows = Vec::<T>::read(Some(&found))?;
        Ok(Found::of(&rows, value))
    }

    async fn stream(&self, query: &Query) -> Result<Found, Failure> {
        let mut all = Found::default();
        let mut stream = self.orm.execute_stream(&query.query, serde_json::from_value(json!({}))?, &self.options, None).await?;
        while let Some(batch) = stream.next().await {
            for line in batch? {
                all.add(Found { rows: 1, checksum: LineItem::read(Some(&line))?.extended_price });
            }
        }
        Ok(all)
    }

    fn count(&self, query: &str) {
        let mut planned = self.planned.lock().unwrap_or_else(|e| e.into_inner());
        match planned.get(query) {
            Some(calls) => calls.fetch_add(1, Ordering::Relaxed),
            None => planned.entry(query.to_owned()).or_default().fetch_add(1, Ordering::Relaxed),
        };
    }
}

#[async_trait]
impl Reader for OrmReader {
    async fn read(&self, q: &Query, key: Option<i32>) -> Result<Found, Failure> {
        self.count(&q.query);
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

    /// The statements of the plan of each query, for each call: an include of many keys can send some more
    fn trips(&self) -> u64 {
        let planned = self.planned.lock().unwrap_or_else(|e| e.into_inner());
        planned
            .iter()
            .map(|(query, calls)| self.orm.plan(query, &self.options).map_or(1, |p| statements(&p)) * calls.load(Ordering::Relaxed))
            .sum()
    }
}
