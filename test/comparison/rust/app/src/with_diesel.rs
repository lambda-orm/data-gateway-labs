//! Diesel, with a pool of r2d2. The relations to one are read with a JOIN, and the ones to many with another statement
//! (belonging_to and grouped_by), as its guide does. Diesel is synchronous: a query blocks its thread
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};

use async_trait::async_trait;
use chrono::NaiveDate;
use diesel::connection::InstrumentationEvent;
use diesel::dsl::{avg, count_star, sql, sum};
use diesel::pg::PgRowByRowLoadingMode;
use diesel::prelude::*;
use diesel::r2d2::{ConnectionManager, CustomizeConnection, Error, Pool};
use diesel::sql_types::Numeric;
use rust_decimal::Decimal;

use crate::{Failure, Found, Query, Reader, f};

diesel::table! {
    region (region_key) {
        #[sql_name = "r_regionkey"] region_key -> Integer,
        #[sql_name = "r_name"] name -> Text,
        #[sql_name = "r_comment"] remark -> Nullable<Text>,
    }
}
diesel::table! {
    nation (nation_key) {
        #[sql_name = "n_nationkey"] nation_key -> Integer,
        #[sql_name = "n_name"] name -> Text,
        #[sql_name = "n_regionkey"] region_key -> Integer,
        #[sql_name = "n_comment"] remark -> Nullable<Text>,
    }
}
diesel::table! {
    part (part_key) {
        #[sql_name = "p_partkey"] part_key -> Integer,
        #[sql_name = "p_name"] name -> Text,
        #[sql_name = "p_mfgr"] mfgr -> Text,
        #[sql_name = "p_brand"] brand -> Text,
        #[sql_name = "p_type"] kind -> Text,
        #[sql_name = "p_size"] part_size -> Integer,
        #[sql_name = "p_container"] container -> Text,
        #[sql_name = "p_retailprice"] retail_price -> Numeric,
        #[sql_name = "p_comment"] remark -> Text,
    }
}
diesel::table! {
    supplier (supp_key) {
        #[sql_name = "s_suppkey"] supp_key -> Integer,
        #[sql_name = "s_name"] name -> Text,
        #[sql_name = "s_address"] address -> Text,
        #[sql_name = "s_nationkey"] nation_key -> Integer,
        #[sql_name = "s_phone"] phone -> Text,
        #[sql_name = "s_acctbal"] acct_bal -> Numeric,
        #[sql_name = "s_comment"] remark -> Text,
    }
}
diesel::table! {
    customer (cust_key) {
        #[sql_name = "c_custkey"] cust_key -> Integer,
        #[sql_name = "c_name"] name -> Text,
        #[sql_name = "c_address"] address -> Text,
        #[sql_name = "c_nationkey"] nation_key -> Integer,
        #[sql_name = "c_phone"] phone -> Text,
        #[sql_name = "c_acctbal"] acct_bal -> Numeric,
        #[sql_name = "c_mktsegment"] mkt_segment -> Text,
        #[sql_name = "c_comment"] remark -> Text,
    }
}
diesel::table! {
    orders (order_key) {
        #[sql_name = "o_orderkey"] order_key -> Integer,
        #[sql_name = "o_custkey"] cust_key -> Integer,
        #[sql_name = "o_orderstatus"] order_status -> Text,
        #[sql_name = "o_totalprice"] total_price -> Numeric,
        #[sql_name = "o_orderdate"] order_date -> Date,
        #[sql_name = "o_orderpriority"] order_priority -> Text,
        #[sql_name = "o_clerk"] clerk -> Text,
        #[sql_name = "o_shippriority"] ship_priority -> Integer,
        #[sql_name = "o_comment"] remark -> Text,
    }
}
diesel::table! {
    lineitem (order_key, line_number) {
        #[sql_name = "l_orderkey"] order_key -> Integer,
        #[sql_name = "l_partkey"] part_key -> Integer,
        #[sql_name = "l_suppkey"] supp_key -> Integer,
        #[sql_name = "l_linenumber"] line_number -> Integer,
        #[sql_name = "l_quantity"] quantity -> Numeric,
        #[sql_name = "l_extendedprice"] extended_price -> Numeric,
        #[sql_name = "l_discount"] discount -> Numeric,
        #[sql_name = "l_tax"] tax -> Numeric,
        #[sql_name = "l_returnflag"] return_flag -> Text,
        #[sql_name = "l_linestatus"] line_status -> Text,
        #[sql_name = "l_shipdate"] ship_date -> Date,
        #[sql_name = "l_commitdate"] commit_date -> Date,
        #[sql_name = "l_receiptdate"] receipt_date -> Date,
        #[sql_name = "l_shipinstruct"] ship_instruct -> Text,
        #[sql_name = "l_shipmode"] ship_mode -> Text,
        #[sql_name = "l_comment"] remark -> Text,
    }
}
diesel::joinable!(nation -> region (region_key));
diesel::joinable!(supplier -> nation (nation_key));
diesel::joinable!(customer -> nation (nation_key));
diesel::joinable!(orders -> customer (cust_key));
diesel::joinable!(lineitem -> orders (order_key));
diesel::joinable!(lineitem -> part (part_key));
diesel::joinable!(lineitem -> supplier (supp_key));
diesel::allow_columns_to_appear_in_same_group_by_clause!(lineitem::order_key, orders::order_date, orders::ship_priority);
diesel::allow_tables_to_appear_in_same_query!(region, nation, part, supplier, customer, orders, lineitem);
// the chain reads the nation and the region twice: the ones of the customer, and the ones of the supplier
diesel::alias!(nation as from_nation: FromNation, region as from_region: FromRegion);

#[derive(Queryable, Selectable)]
#[diesel(table_name = region)]
struct Region {
    region_key: i32,
    name: String,
    remark: Option<String>,
}

#[derive(Queryable, Selectable)]
#[diesel(table_name = nation)]
struct Nation {
    nation_key: i32,
    name: String,
    region_key: i32,
    remark: Option<String>,
}

#[derive(Queryable, Selectable)]
#[diesel(table_name = part)]
struct Part {
    part_key: i32,
    name: String,
    mfgr: String,
    brand: String,
    kind: String,
    part_size: i32,
    container: String,
    retail_price: Decimal,
    remark: String,
}

#[derive(Queryable, Selectable, Identifiable)]
#[diesel(table_name = supplier, primary_key(supp_key))]
struct Supplier {
    supp_key: i32,
    name: String,
    address: String,
    nation_key: i32,
    phone: String,
    acct_bal: Decimal,
    remark: String,
}

#[derive(Queryable, Selectable, Identifiable)]
#[diesel(table_name = customer, primary_key(cust_key))]
struct Customer {
    cust_key: i32,
    name: String,
    address: String,
    nation_key: i32,
    phone: String,
    acct_bal: Decimal,
    mkt_segment: String,
    remark: String,
}

#[derive(Queryable, Selectable, Identifiable, Associations)]
#[diesel(table_name = orders, primary_key(order_key), belongs_to(Customer, foreign_key = cust_key))]
struct Order {
    order_key: i32,
    cust_key: i32,
    order_status: String,
    total_price: Decimal,
    order_date: NaiveDate,
    order_priority: String,
    clerk: String,
    ship_priority: i32,
    remark: String,
}

#[derive(Queryable, Selectable, Identifiable, Associations)]
#[diesel(table_name = lineitem, primary_key(order_key, line_number))]
#[diesel(belongs_to(Order, foreign_key = order_key), belongs_to(Supplier, foreign_key = supp_key))]
struct LineItem {
    order_key: i32,
    part_key: i32,
    supp_key: i32,
    line_number: i32,
    quantity: Decimal,
    extended_price: Decimal,
    discount: Decimal,
    tax: Decimal,
    return_flag: String,
    line_status: String,
    ship_date: NaiveDate,
    commit_date: NaiveDate,
    receipt_date: NaiveDate,
    ship_instruct: String,
    ship_mode: String,
    remark: String,
}

type LineDetail = (i32, i32, NaiveDate, String, String, String, String, Decimal);
type Totals = (Option<Decimal>, Option<Decimal>, Option<Decimal>, Option<Decimal>, Option<Decimal>, Option<Decimal>, Option<Decimal>, i64);

/// The price without the discount: Diesel has no operation with a number at its left
macro_rules! net {
    () => {
        sql::<Numeric>("l_extendedprice * (1 - l_discount)")
    };
}

fn lines(rows: &[LineItem]) -> f64 {
    rows.iter().map(|l| f(l.extended_price)).sum()
}
fn total(value: Option<Decimal>) -> f64 {
    value.map_or(f64::NAN, f)
}
fn region_key(region: &Region) -> f64 {
    f64::from(region.region_key)
}

#[derive(Debug)]
struct Count(Arc<AtomicU64>);

impl CustomizeConnection<PgConnection, Error> for Count {
    fn on_acquire(&self, connection: &mut PgConnection) -> Result<(), Error> {
        let statements = self.0.clone();
        connection.set_instrumentation(move |event: InstrumentationEvent<'_>| {
            if matches!(event, InstrumentationEvent::StartQuery { .. }) {
                statements.fetch_add(1, Ordering::Relaxed);
            }
        });
        Ok(())
    }
}

pub struct DieselReader {
    pool: Pool<ConnectionManager<PgConnection>>,
    statements: Arc<AtomicU64>,
}

impl DieselReader {
    pub fn open() -> Result<DieselReader, Failure> {
        let statements = Arc::new(AtomicU64::new(0));
        let pool = Pool::builder()
            .max_size(10)
            // without a SELECT 1 before each query: the pools of the other libraries do not send it
            .test_on_check_out(false)
            .connection_customizer(Box::new(Count(statements.clone())))
            .build(ConnectionManager::new(std::env::var("DATABASE_URL")?))?;
        Ok(DieselReader { pool, statements })
    }

    fn query(&self, q: &Query, key: Option<i32>) -> Result<Found, Failure> {
        let db = &mut *self.pool.get()?;
        let (last, key) = (q.number("last"), key.unwrap_or_default());
        let by_line = (lineitem::order_key, lineitem::line_number);
        Ok(match q.shape.as_str() {
            "find" => {
                let found = orders::table.find(key).select(Order::as_select()).first(db)?;
                Found { rows: 1, checksum: f(found.total_price) }
            }
            "line" => {
                let rows = lineitem::table.select(LineItem::as_select()).order(by_line).limit(q.size as i64).load(db)?;
                Found::of(&rows, |l| f(l.extended_price))
            }
            "stream" => {
                let mut all = Found::default();
                let query = lineitem::table.select(LineItem::as_select()).order(by_line).limit(q.size as i64);
                for line in query.load_iter::<LineItem, PgRowByRowLoadingMode>(db)? {
                    all.add(Found { rows: 1, checksum: f(line?.extended_price) });
                }
                all
            }
            "price" => {
                let rows: Vec<(i32, i32, Decimal)> = lineitem::table
                    .select((lineitem::order_key, lineitem::line_number, lineitem::extended_price))
                    .order(by_line)
                    .limit(q.size as i64)
                    .load(db)?;
                Found::of(&rows, |l| f(l.2))
            }
            "order" => {
                let rows = orders::table
                    .filter(orders::cust_key.eq(key))
                    .order((orders::order_date.desc(), orders::order_key))
                    .limit(q.size as i64)
                    .select(Order::as_select())
                    .load(db)?;
                Found::of(&rows, |o| f(o.total_price))
            }
            "orderCustomer" => {
                let rows: Vec<(Order, Customer)> = orders::table
                    .inner_join(customer::table)
                    .filter(orders::order_key.le(last))
                    .select((Order::as_select(), Customer::as_select()))
                    .load(db)?;
                Found::of(&rows, |(o, c)| f(o.total_price) + f(c.acct_bal))
            }
            "orderLines" => {
                let found = orders::table.filter(orders::order_key.le(last)).select(Order::as_select()).load(db)?;
                let of_each: Vec<Vec<LineItem>> = if q.id.starts_with("include.lazy/") {
                    // it has no lazy relations: the program asks for the lines of each order
                    found.iter().map(|o| LineItem::belonging_to(o).select(LineItem::as_select()).load(db)).collect::<Result<_, _>>()?
                } else {
                    LineItem::belonging_to(&found).select(LineItem::as_select()).load(db)?.grouped_by(&found)
                };
                let rows: Vec<_> = found.into_iter().zip(of_each).collect();
                Found::of(&rows, |(o, l)| f(o.total_price) + lines(l))
            }
            "orderFull" => {
                let (order, customer) = orders::table
                    .inner_join(customer::table)
                    .filter(orders::order_key.eq(key))
                    .select((Order::as_select(), Customer::as_select()))
                    .first(db)?;
                let found = LineItem::belonging_to(&order).select(LineItem::as_select()).load(db)?;
                Found { rows: 1, checksum: f(order.total_price) + f(customer.acct_bal) + lines(&found) }
            }
            "chain" => {
                let rows: Vec<((LineItem, Order, Customer, Nation, Region), (Part, Supplier, Nation, Region))> = lineitem::table
                    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table.inner_join(region::table))))
                    .inner_join(part::table)
                    .inner_join(supplier::table)
                    .inner_join(from_nation.on(from_nation.field(nation::nation_key).eq(supplier::nation_key)))
                    .inner_join(from_region.on(from_region.field(region::region_key).eq(from_nation.field(nation::region_key))))
                    .filter(lineitem::order_key.le(last))
                    // an alias has no as_select: here the columns are the ones of the tables
                    .select((
                        (lineitem::all_columns, orders::all_columns, customer::all_columns, nation::all_columns, region::all_columns),
                        (part::all_columns, supplier::all_columns, from_nation.fields(nation::all_columns), from_region.fields(region::all_columns)),
                    ))
                    .load(db)?;
                Found::of(&rows, |((l, o, c, _, r), (p, s, _, of_supplier))| {
                    f(l.extended_price) + f(o.total_price) + f(c.acct_bal) + region_key(r) + f(p.retail_price) + f(s.acct_bal) + region_key(of_supplier)
                })
            }
            "tree" => {
                let customers = customer::table
                    .inner_join(nation::table.inner_join(region::table))
                    .select((Customer::as_select(), (Nation::as_select(), Region::as_select())));
                let found: Vec<(Customer, (Nation, Region))> = if !q.has("last") {
                    customers.filter(customer::cust_key.eq(key)).load(db)?
                } else {
                    customers.filter(customer::cust_key.le(last)).load(db)?
                };
                let (customers, nations): (Vec<_>, Vec<_>) = found.into_iter().unzip();
                let of_customers = Order::belonging_to(&customers).select(Order::as_select()).load(db)?;
                let of_orders = LineItem::belonging_to(&of_customers)
                    .inner_join(part::table)
                    .inner_join(supplier::table)
                    .select((LineItem::as_select(), (Part::as_select(), Supplier::as_select())))
                    .load::<(LineItem, (Part, Supplier))>(db)?
                    .grouped_by(&of_customers);
                let of_customers = of_customers.into_iter().zip(of_orders).collect::<Vec<_>>().grouped_by(&customers);
                let rows: Vec<_> = customers.into_iter().zip(nations).zip(of_customers).collect();
                Found::of(&rows, |((c, (_, r)), orders)| {
                    let line = |(l, (p, s)): &(LineItem, (Part, Supplier))| f(l.extended_price) + f(p.retail_price) + f(s.acct_bal);
                    f(c.acct_bal) + region_key(r) + orders.iter().map(|(o, l)| f(o.total_price) + l.iter().map(line).sum::<f64>()).sum::<f64>()
                })
            }
            "deep" => {
                type Line = (LineItem, (Part, Order, Customer, Nation, Region));
                let suppliers = supplier::table.filter(supplier::supp_key.le(last)).select(Supplier::as_select()).load(db)?;
                let of_suppliers = LineItem::belonging_to(&suppliers)
                    .inner_join(part::table)
                    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table.inner_join(region::table))))
                    .select((
                        LineItem::as_select(),
                        (Part::as_select(), Order::as_select(), Customer::as_select(), Nation::as_select(), Region::as_select()),
                    ))
                    .load::<Line>(db)?
                    .grouped_by(&suppliers);
                let rows: Vec<_> = suppliers.into_iter().zip(of_suppliers).collect();
                Found::of(&rows, |(s, l)| {
                    let line = |(l, (p, o, c, _, r)): &Line| {
                        f(l.extended_price) + f(p.retail_price) + f(o.total_price) + f(c.acct_bal) + region_key(r)
                    };
                    f(s.acct_bal) + l.iter().map(line).sum::<f64>()
                })
            }
            "detail" => {
                let query = lineitem::table
                    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table)))
                    .inner_join(part::table)
                    .inner_join(supplier::table)
                    .select((
                        lineitem::order_key,
                        lineitem::line_number,
                        orders::order_date,
                        customer::name,
                        nation::name,
                        part::name,
                        supplier::name,
                        lineitem::extended_price,
                    ));
                let rows: Vec<LineDetail> = if last > 0 {
                    query.filter(lineitem::order_key.le(last)).load(db)?
                } else {
                    query
                        .filter(orders::order_date.ge(q.day("from")).and(orders::order_date.lt(q.day("until"))))
                        .filter(customer::mkt_segment.eq(q.text("segment")).and(part::brand.eq(q.text("brand"))))
                        .load(db)?
                };
                Found::of(&rows, |l| f(l.7))
            }
            "top" => {
                let rows: Vec<(i32, NaiveDate, i32, Option<Decimal>)> = lineitem::table
                    .inner_join(orders::table.inner_join(customer::table))
                    .filter(customer::mkt_segment.eq(q.text("segment")))
                    .filter(orders::order_date.lt(q.day("day")).and(lineitem::ship_date.gt(q.day("day"))))
                    .group_by((lineitem::order_key, orders::order_date, orders::ship_priority))
                    .select((lineitem::order_key, orders::order_date, orders::ship_priority, sum(net!())))
                    .order((sum(net!()).desc(), orders::order_date))
                    .limit(q.size as i64)
                    .load(db)?;
                Found::of(&rows, |t| total(t.3))
            }
            "pricing" => {
                let rows: Vec<((String, String), Totals)> = lineitem::table
                    .filter(lineitem::ship_date.le(q.day("until")))
                    .group_by((lineitem::return_flag, lineitem::line_status))
                    .select((
                        (lineitem::return_flag, lineitem::line_status),
                        (
                            sum(lineitem::quantity),
                            sum(lineitem::extended_price),
                            sum(net!()),
                            sum(sql::<Numeric>("l_extendedprice * (1 - l_discount) * (1 + l_tax)")),
                            avg(lineitem::quantity),
                            avg(lineitem::extended_price),
                            avg(lineitem::discount),
                            count_star(),
                        ),
                    ))
                    .order((lineitem::return_flag, lineitem::line_status))
                    .load(db)?;
                Found::of(&rows, |(_, t)| total(t.3))
            }
            "nation" => {
                let rows: Vec<(String, i64, Option<Decimal>)> = lineitem::table
                    .inner_join(orders::table)
                    .inner_join(supplier::table.inner_join(nation::table.inner_join(region::table)))
                    .filter(orders::order_date.ge(q.day("from")).and(orders::order_date.lt(q.day("until"))))
                    .filter(region::name.eq(q.text("region")))
                    .group_by(nation::name)
                    .select((nation::name, count_star(), sum(net!())))
                    .order(nation::name)
                    .load(db)?;
                Found::of(&rows, |n| total(n.2) + n.1 as f64)
            }
            "customerTotal" => {
                let rows: Vec<(i32, i64, Option<Decimal>)> = orders::table
                    .group_by(orders::cust_key)
                    .having(count_star().ge(i64::from(q.number("least"))))
                    .select((orders::cust_key, count_star(), sum(orders::total_price)))
                    .load(db)?;
                Found::of(&rows, |c| total(c.2) + c.1 as f64)
            }
            "status" => {
                let rows: Vec<(String, i64, Option<Decimal>)> = orders::table
                    .filter(orders::cust_key.eq(key))
                    .group_by(orders::order_status)
                    .select((orders::order_status, count_star(), sum(orders::total_price)))
                    .load(db)?;
                Found::of(&rows, |s| total(s.2) + s.1 as f64)
            }
            "partLine" => {
                let rows: Vec<(i32, String, Decimal, Decimal)> = lineitem::table
                    .inner_join(part::table)
                    .filter(lineitem::order_key.eq(key))
                    .select((lineitem::line_number, part::name, lineitem::quantity, lineitem::extended_price))
                    .load(db)?;
                Found::of(&rows, |l| f(l.3))
            }
            shape => return Err(format!("no shape {shape}").into()),
        })
    }
}

#[async_trait]
impl Reader for DieselReader {
    async fn read(&self, query: &Query, key: Option<i32>) -> Result<Found, Failure> {
        tokio::task::block_in_place(|| self.query(query, key))
    }

    fn trips(&self) -> u64 {
        self.statements.load(Ordering::Relaxed)
    }
}
