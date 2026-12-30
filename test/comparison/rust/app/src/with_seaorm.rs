//! SeaORM 2, on sqlx. The relation to one of include.one is read with a JOIN (find_also_related), and the others with its loaders
//! (load_one and load_many), that send a statement for each relation: its Entity Loader reaches only two levels
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::Duration;

use async_trait::async_trait;
use futures::TryStreamExt;
use sea_orm::prelude::{Date, Decimal};
use sea_orm::sea_query::{Alias, Expr, ExprTrait, Func, SimpleExpr};
use sea_orm::{
    ColumnTrait, ConnectOptions, Database, DatabaseConnection, DbErr, EntityTrait, JoinType, LoaderTrait, Order as Sort, QueryFilter, QueryOrder,
    QuerySelect, Related, RelationDef, Select,
};

use crate::{Failure, Found, Query, Reader, f};

mod region {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "region")]
    pub struct Model {
        #[sea_orm(column_name = "r_regionkey", primary_key, auto_increment = false)]
        pub region_key: i32,
        #[sea_orm(column_name = "r_name")]
        pub name: String,
        #[sea_orm(column_name = "r_comment")]
        pub remark: Option<String>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod nation {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "nation")]
    pub struct Model {
        #[sea_orm(column_name = "n_nationkey", primary_key, auto_increment = false)]
        pub nation_key: i32,
        #[sea_orm(column_name = "n_name")]
        pub name: String,
        #[sea_orm(column_name = "n_regionkey")]
        pub region_key: i32,
        #[sea_orm(column_name = "n_comment")]
        pub remark: Option<String>,
        #[sea_orm(belongs_to, from = "region_key", to = "region_key")]
        pub region: BelongsTo<super::region::Entity>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod part {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "part")]
    pub struct Model {
        #[sea_orm(column_name = "p_partkey", primary_key, auto_increment = false)]
        pub part_key: i32,
        #[sea_orm(column_name = "p_name")]
        pub name: String,
        #[sea_orm(column_name = "p_mfgr")]
        pub mfgr: String,
        #[sea_orm(column_name = "p_brand")]
        pub brand: String,
        #[sea_orm(column_name = "p_type")]
        pub kind: String,
        #[sea_orm(column_name = "p_size")]
        pub part_size: i32,
        #[sea_orm(column_name = "p_container")]
        pub container: String,
        #[sea_orm(column_name = "p_retailprice", column_type = "Decimal(Some((15, 2)))")]
        pub retail_price: Decimal,
        #[sea_orm(column_name = "p_comment")]
        pub remark: String,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod supplier {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "supplier")]
    pub struct Model {
        #[sea_orm(column_name = "s_suppkey", primary_key, auto_increment = false)]
        pub supp_key: i32,
        #[sea_orm(column_name = "s_name")]
        pub name: String,
        #[sea_orm(column_name = "s_address")]
        pub address: String,
        #[sea_orm(column_name = "s_nationkey")]
        pub nation_key: i32,
        #[sea_orm(column_name = "s_phone")]
        pub phone: String,
        #[sea_orm(column_name = "s_acctbal", column_type = "Decimal(Some((15, 2)))")]
        pub acct_bal: Decimal,
        #[sea_orm(column_name = "s_comment")]
        pub remark: String,
        #[sea_orm(belongs_to, from = "nation_key", to = "nation_key")]
        pub nation: BelongsTo<super::nation::Entity>,
        #[sea_orm(has_many)]
        pub line_items: HasMany<super::line_item::Entity>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod customer {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "customer")]
    pub struct Model {
        #[sea_orm(column_name = "c_custkey", primary_key, auto_increment = false)]
        pub cust_key: i32,
        #[sea_orm(column_name = "c_name")]
        pub name: String,
        #[sea_orm(column_name = "c_address")]
        pub address: String,
        #[sea_orm(column_name = "c_nationkey")]
        pub nation_key: i32,
        #[sea_orm(column_name = "c_phone")]
        pub phone: String,
        #[sea_orm(column_name = "c_acctbal", column_type = "Decimal(Some((15, 2)))")]
        pub acct_bal: Decimal,
        #[sea_orm(column_name = "c_mktsegment")]
        pub mkt_segment: String,
        #[sea_orm(column_name = "c_comment")]
        pub remark: String,
        #[sea_orm(belongs_to, from = "nation_key", to = "nation_key")]
        pub nation: BelongsTo<super::nation::Entity>,
        #[sea_orm(has_many)]
        pub orders: HasMany<super::order::Entity>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod order {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "orders")]
    pub struct Model {
        #[sea_orm(column_name = "o_orderkey", primary_key, auto_increment = false)]
        pub order_key: i32,
        #[sea_orm(column_name = "o_custkey")]
        pub cust_key: i32,
        #[sea_orm(column_name = "o_orderstatus")]
        pub order_status: String,
        #[sea_orm(column_name = "o_totalprice", column_type = "Decimal(Some((15, 2)))")]
        pub total_price: Decimal,
        #[sea_orm(column_name = "o_orderdate")]
        pub order_date: Date,
        #[sea_orm(column_name = "o_orderpriority")]
        pub order_priority: String,
        #[sea_orm(column_name = "o_clerk")]
        pub clerk: String,
        #[sea_orm(column_name = "o_shippriority")]
        pub ship_priority: i32,
        #[sea_orm(column_name = "o_comment")]
        pub remark: String,
        #[sea_orm(belongs_to, from = "cust_key", to = "cust_key")]
        pub customer: BelongsTo<super::customer::Entity>,
        #[sea_orm(has_many)]
        pub line_items: HasMany<super::line_item::Entity>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

mod line_item {
    use sea_orm::entity::prelude::*;

    #[sea_orm::model]
    #[derive(Clone, Debug, PartialEq, Eq, DeriveEntityModel)]
    #[sea_orm(table_name = "lineitem")]
    pub struct Model {
        #[sea_orm(column_name = "l_orderkey", primary_key, auto_increment = false)]
        pub order_key: i32,
        #[sea_orm(column_name = "l_partkey")]
        pub part_key: i32,
        #[sea_orm(column_name = "l_suppkey")]
        pub supp_key: i32,
        #[sea_orm(column_name = "l_linenumber", primary_key, auto_increment = false)]
        pub line_number: i32,
        #[sea_orm(column_name = "l_quantity", column_type = "Decimal(Some((15, 2)))")]
        pub quantity: Decimal,
        #[sea_orm(column_name = "l_extendedprice", column_type = "Decimal(Some((15, 2)))")]
        pub extended_price: Decimal,
        #[sea_orm(column_name = "l_discount", column_type = "Decimal(Some((15, 2)))")]
        pub discount: Decimal,
        #[sea_orm(column_name = "l_tax", column_type = "Decimal(Some((15, 2)))")]
        pub tax: Decimal,
        #[sea_orm(column_name = "l_returnflag")]
        pub return_flag: String,
        #[sea_orm(column_name = "l_linestatus")]
        pub line_status: String,
        #[sea_orm(column_name = "l_shipdate")]
        pub ship_date: Date,
        #[sea_orm(column_name = "l_commitdate")]
        pub commit_date: Date,
        #[sea_orm(column_name = "l_receiptdate")]
        pub receipt_date: Date,
        #[sea_orm(column_name = "l_shipinstruct")]
        pub ship_instruct: String,
        #[sea_orm(column_name = "l_shipmode")]
        pub ship_mode: String,
        #[sea_orm(column_name = "l_comment")]
        pub remark: String,
        #[sea_orm(belongs_to, from = "order_key", to = "order_key")]
        pub order: BelongsTo<super::order::Entity>,
        #[sea_orm(belongs_to, from = "part_key", to = "part_key")]
        pub part: BelongsTo<super::part::Entity>,
        #[sea_orm(belongs_to, from = "supp_key", to = "supp_key")]
        pub supplier: BelongsTo<super::supplier::Entity>,
    }

    impl ActiveModelBehavior for ActiveModel {}
}

use customer::Column as C;
use line_item::Column as L;
use order::Column as O;

type LineDetail = (i32, i32, Date, String, String, String, String, Decimal);
type Pricing = (String, String, Decimal, Decimal, Decimal, Decimal, Decimal, Decimal, Decimal, i64);

/// A customer with its nation and its region
type Customer = (customer::Model, nation::Model, region::Model);

/// The relation of an entity to another
fn to<A: Related<B>, B: EntityTrait>() -> RelationDef {
    A::to()
}

fn all<T>(found: Vec<Option<T>>) -> Result<Vec<T>, DbErr> {
    found.into_iter().map(|one| one.ok_or_else(|| DbErr::RecordNotFound("a relation to one".into()))).collect()
}

/// The price without the discount
fn net() -> SimpleExpr {
    Expr::col(L::ExtendedPrice).mul(Expr::val(1).sub(Expr::col(L::Discount)))
}

fn sum(value: SimpleExpr) -> SimpleExpr {
    Func::sum(value).into()
}

fn count() -> SimpleExpr {
    Func::count(Expr::val(1)).into()
}

fn lines(rows: &[line_item::Model]) -> f64 {
    rows.iter().map(|l| f(l.extended_price)).sum()
}

fn region_key((_, _, region): &Customer) -> f64 {
    f64::from(region.region_key)
}

pub struct SeaReader {
    db: DatabaseConnection,
    statements: Arc<AtomicU64>,
}

impl SeaReader {
    pub async fn open() -> Result<SeaReader, Failure> {
        let mut options = ConnectOptions::new(std::env::var("DATABASE_URL")?);
        // without a ping before each query: the pools of the other libraries do not send it
        options.max_connections(10).test_before_acquire(false).sqlx_logging(false).acquire_timeout(Duration::from_secs(600));
        let mut db = Database::connect(options).await?;
        let statements = Arc::new(AtomicU64::new(0));
        let counter = statements.clone();
        db.set_metric_callback(move |_| {
            counter.fetch_add(1, Ordering::Relaxed);
        });
        Ok(SeaReader { db, statements })
    }

    /// The nation and the region of each customer
    async fn with_nation(&self, customers: Vec<customer::Model>) -> Result<Vec<Customer>, DbErr> {
        let nations = all(customers.load_one(nation::Entity, &self.db).await?)?;
        let regions = all(nations.load_one(region::Entity, &self.db).await?)?;
        Ok(customers.into_iter().zip(nations).zip(regions).map(|((c, n), r)| (c, n, r)).collect())
    }

    /// The order of each line, with its customer up to the region
    async fn with_customer(&self, lines: &Vec<line_item::Model>) -> Result<Vec<(order::Model, Customer)>, DbErr> {
        let orders = all(lines.load_one(order::Entity, &self.db).await?)?;
        let customers = self.with_nation(all(orders.load_one(customer::Entity, &self.db).await?)?).await?;
        Ok(orders.into_iter().zip(customers).collect())
    }

    async fn order_lines(&self, q: &Query) -> Result<Found, DbErr> {
        let db = &self.db;
        let orders = order::Entity::find().filter(O::OrderKey.lte(q.number("last"))).all(db).await?;
        let of_each = if q.id.starts_with("include.lazy/") {
            // it has no lazy relations: the program asks for the lines of each order
            let mut of_each = Vec::with_capacity(orders.len());
            for order in &orders {
                of_each.push(line_item::Entity::find().filter(L::OrderKey.eq(order.order_key)).all(db).await?);
            }
            of_each
        } else {
            orders.load_many(line_item::Entity, db).await?
        };
        let rows: Vec<_> = orders.into_iter().zip(of_each).collect();
        Ok(Found::of(&rows, |(o, l)| f(o.total_price) + lines(l)))
    }

    async fn chain(&self, q: &Query) -> Result<Found, DbErr> {
        let db = &self.db;
        let found = line_item::Entity::find().filter(L::OrderKey.lte(q.number("last"))).all(db).await?;
        let orders = self.with_customer(&found).await?;
        let parts = all(found.load_one(part::Entity, db).await?)?;
        let suppliers = all(found.load_one(supplier::Entity, db).await?)?;
        let nations = all(suppliers.load_one(nation::Entity, db).await?)?;
        let regions = all(nations.load_one(region::Entity, db).await?)?;
        let suppliers = suppliers.into_iter().zip(nations).zip(regions);
        let rows: Vec<_> = found.into_iter().zip(orders).zip(parts).zip(suppliers).collect();
        Ok(Found::of(&rows, |(((l, (o, c)), p), ((s, _), r))| {
            f(l.extended_price) + f(o.total_price) + f(c.0.acct_bal) + region_key(c) + f(p.retail_price) + f(s.acct_bal) + f64::from(r.region_key)
        }))
    }

    async fn tree(&self, q: &Query, key: i32) -> Result<Found, DbErr> {
        let db = &self.db;
        let which = if q.has("last") { C::CustKey.lte(q.number("last")) } else { C::CustKey.eq(key) };
        let customers = customer::Entity::find().filter(which).all(db).await?;
        let of_customers = customers.load_many(order::Entity, db).await?;
        let sizes: Vec<_> = of_customers.iter().map(Vec::len).collect();
        // the loaders work on a flat list: each level is loaded, and then given to its parents
        let orders: Vec<_> = of_customers.into_iter().flatten().collect();
        let of_orders = orders.load_many(line_item::Entity, db).await?;
        let counts: Vec<_> = of_orders.iter().map(Vec::len).collect();
        let found: Vec<_> = of_orders.into_iter().flatten().collect();
        let parts = all(found.load_one(part::Entity, db).await?)?;
        let suppliers = all(found.load_one(supplier::Entity, db).await?)?;
        let mut found = found.into_iter().zip(parts).zip(suppliers);
        let mut orders = orders.into_iter().zip(counts).map(|(o, n)| (o, found.by_ref().take(n).collect::<Vec<_>>()));
        let customers = self.with_nation(customers).await?.into_iter();
        let rows: Vec<_> = customers.zip(sizes).map(|(c, n)| (c, orders.by_ref().take(n).collect::<Vec<_>>())).collect();
        Ok(Found::of(&rows, |(c, orders)| {
            let line = |((l, p), s): &((line_item::Model, part::Model), supplier::Model)| f(l.extended_price) + f(p.retail_price) + f(s.acct_bal);
            f(c.0.acct_bal) + region_key(c) + orders.iter().map(|(o, l)| f(o.total_price) + l.iter().map(line).sum::<f64>()).sum::<f64>()
        }))
    }

    async fn deep(&self, q: &Query) -> Result<Found, DbErr> {
        let db = &self.db;
        let suppliers = supplier::Entity::find().filter(supplier::Column::SuppKey.lte(q.number("last"))).all(db).await?;
        let of_suppliers = suppliers.load_many(line_item::Entity, db).await?;
        let sizes: Vec<_> = of_suppliers.iter().map(Vec::len).collect();
        let found: Vec<_> = of_suppliers.into_iter().flatten().collect();
        let parts = all(found.load_one(part::Entity, db).await?)?;
        let orders = self.with_customer(&found).await?;
        let mut found = found.into_iter().zip(parts).zip(orders);
        let rows: Vec<_> = suppliers.into_iter().zip(sizes).map(|(s, n)| (s, found.by_ref().take(n).collect::<Vec<_>>())).collect();
        Ok(Found::of(&rows, |(s, found)| {
            let line = |((l, p), (o, c)): &((line_item::Model, part::Model), (order::Model, Customer))| {
                f(l.extended_price) + f(p.retail_price) + f(o.total_price) + f(c.0.acct_bal) + region_key(c)
            };
            f(s.acct_bal) + found.iter().map(line).sum::<f64>()
        }))
    }

    async fn detail(&self, q: &Query) -> Result<Found, DbErr> {
        let query = line_item::Entity::find()
            .select_only()
            .columns([L::OrderKey, L::LineNumber])
            .column(O::OrderDate)
            .column_as(C::Name, "customer")
            .column_as(nation::Column::Name, "nation")
            .column_as(part::Column::Name, "part")
            .column_as(supplier::Column::Name, "supplier")
            .column(L::ExtendedPrice)
            .inner_join(order::Entity)
            .join(JoinType::InnerJoin, to::<order::Entity, customer::Entity>())
            .join(JoinType::InnerJoin, to::<customer::Entity, nation::Entity>())
            .inner_join(part::Entity)
            .inner_join(supplier::Entity);
        let query = if !q.has("last") {
            query
                .filter(O::OrderDate.gte(q.day("from")).and(O::OrderDate.lt(q.day("until"))))
                .filter(C::MktSegment.eq(q.text("segment")).and(part::Column::Brand.eq(q.text("brand"))))
        } else {
            query.filter(L::OrderKey.lte(q.number("last")))
        };
        let rows: Vec<LineDetail> = query.into_tuple().all(&self.db).await?;
        Ok(Found::of(&rows, |l| f(l.7)))
    }

    async fn totals(&self, q: &Query, key: i32) -> Result<Found, DbErr> {
        let db = &self.db;
        let orders = |by: O| -> Select<order::Entity> {
            order::Entity::find().select_only().column(by).column_as(count(), "orders").column_as(O::TotalPrice.sum(), "total").group_by(by)
        };
        Ok(match q.shape.as_str() {
            "customerTotal" => {
                let rows: Vec<(i32, i64, Decimal)> = orders(O::CustKey).having(count().gte(q.number("least"))).into_tuple().all(db).await?;
                Found::of(&rows, |c| f(c.2) + c.1 as f64)
            }
            "status" => {
                let rows: Vec<(String, i64, Decimal)> = orders(O::OrderStatus).filter(O::CustKey.eq(key)).into_tuple().all(db).await?;
                Found::of(&rows, |s| f(s.2) + s.1 as f64)
            }
            "top" => {
                let rows: Vec<(i32, Date, i32, Decimal)> = line_item::Entity::find()
                    .select_only()
                    .column(L::OrderKey)
                    .columns([O::OrderDate, O::ShipPriority])
                    .column_as(sum(net()), "revenue")
                    .inner_join(order::Entity)
                    .join(JoinType::InnerJoin, to::<order::Entity, customer::Entity>())
                    .filter(C::MktSegment.eq(q.text("segment")).and(O::OrderDate.lt(q.day("day"))).and(L::ShipDate.gt(q.day("day"))))
                    .group_by(L::OrderKey)
                    .group_by(O::OrderDate)
                    .group_by(O::ShipPriority)
                    .order_by(Expr::col(Alias::new("revenue")), Sort::Desc)
                    .order_by_asc(O::OrderDate)
                    .limit(q.size)
                    .into_tuple()
                    .all(db)
                    .await?;
                Found::of(&rows, |t| f(t.3))
            }
            "nation" => {
                let rows: Vec<(String, i64, Decimal)> = line_item::Entity::find()
                    .select_only()
                    .column(nation::Column::Name)
                    .column_as(count(), "lines")
                    .column_as(sum(net()), "total")
                    .inner_join(order::Entity)
                    .inner_join(supplier::Entity)
                    .join(JoinType::InnerJoin, to::<supplier::Entity, nation::Entity>())
                    .join(JoinType::InnerJoin, to::<nation::Entity, region::Entity>())
                    .filter(O::OrderDate.gte(q.day("from")).and(O::OrderDate.lt(q.day("until"))))
                    .filter(region::Column::Name.eq(q.text("region")))
                    .group_by(nation::Column::Name)
                    .order_by_asc(nation::Column::Name)
                    .into_tuple()
                    .all(db)
                    .await?;
                Found::of(&rows, |n| f(n.2) + n.1 as f64)
            }
            _ => {
                let rows: Vec<Pricing> = line_item::Entity::find()
                    .select_only()
                    .columns([L::ReturnFlag, L::LineStatus])
                    .column_as(L::Quantity.sum(), "sum_qty")
                    .column_as(L::ExtendedPrice.sum(), "sum_base")
                    .column_as(sum(net()), "sum_disc")
                    .column_as(sum(net().mul(Expr::val(1).add(Expr::col(L::Tax)))), "sum_charge")
                    .column_as(L::Quantity.avg(), "avg_qty")
                    .column_as(L::ExtendedPrice.avg(), "avg_price")
                    .column_as(L::Discount.avg(), "avg_disc")
                    .column_as(count(), "orders")
                    .filter(L::ShipDate.lte(q.day("until")))
                    .group_by(L::ReturnFlag)
                    .group_by(L::LineStatus)
                    .order_by_asc(L::ReturnFlag)
                    .order_by_asc(L::LineStatus)
                    .into_tuple()
                    .all(db)
                    .await?;
                Found::of(&rows, |p| f(p.5))
            }
        })
    }
}

#[async_trait]
impl Reader for SeaReader {
    async fn read(&self, q: &Query, key: Option<i32>) -> Result<Found, Failure> {
        let (db, key) = (&self.db, key.unwrap_or_default());
        let by_line = || line_item::Entity::find().order_by_asc(L::OrderKey).order_by_asc(L::LineNumber).limit(q.size);
        Ok(match q.shape.as_str() {
            "find" => {
                let found = order::Entity::find_by_id(key).one(db).await?.ok_or("no order")?;
                Found { rows: 1, checksum: f(found.total_price) }
            }
            "line" => Found::of(&by_line().all(db).await?, |l| f(l.extended_price)),
            "stream" => {
                let mut all = Found::default();
                let mut rows = by_line().stream(db).await?;
                while let Some(line) = rows.try_next().await? {
                    all.add(Found { rows: 1, checksum: f(line.extended_price) });
                }
                all
            }
            "price" => {
                let rows: Vec<(i32, i32, Decimal)> =
                    by_line().select_only().columns([L::OrderKey, L::LineNumber, L::ExtendedPrice]).into_tuple().all(db).await?;
                Found::of(&rows, |l| f(l.2))
            }
            "order" => {
                let query = order::Entity::find().filter(O::CustKey.eq(key)).order_by_desc(O::OrderDate).order_by_asc(O::OrderKey).limit(q.size);
                Found::of(&query.all(db).await?, |o| f(o.total_price))
            }
            "orderCustomer" => {
                let rows = order::Entity::find().filter(O::OrderKey.lte(q.number("last"))).find_also_related(customer::Entity).all(db).await?;
                Found::of(&rows, |(o, c)| f(o.total_price) + c.as_ref().map_or(f64::NAN, |c| f(c.acct_bal)))
            }
            "orderLines" => self.order_lines(q).await?,
            "orderFull" => {
                let found = order::Entity::find_by_id(key).find_also_related(customer::Entity).one(db).await?;
                let Some((order, Some(customer))) = found else { return Err("no order".into()) };
                let of_order = line_item::Entity::find().filter(L::OrderKey.eq(key)).all(db).await?;
                Found { rows: 1, checksum: f(order.total_price) + f(customer.acct_bal) + lines(&of_order) }
            }
            "chain" => self.chain(q).await?,
            "tree" => self.tree(q, key).await?,
            "deep" => self.deep(q).await?,
            "detail" => self.detail(q).await?,
            "partLine" => {
                let rows: Vec<(i32, String, Decimal, Decimal)> = line_item::Entity::find()
                    .select_only()
                    .column(L::LineNumber)
                    .column(part::Column::Name)
                    .columns([L::Quantity, L::ExtendedPrice])
                    .inner_join(part::Entity)
                    .filter(L::OrderKey.eq(key))
                    .into_tuple()
                    .all(db)
                    .await?;
                Found::of(&rows, |l| f(l.3))
            }
            "pricing" | "nation" | "top" | "customerTotal" | "status" => self.totals(q, key).await?,
            shape => return Err(format!("no shape {shape}").into()),
        })
    }

    fn trips(&self) -> u64 {
        self.statements.load(Ordering::Relaxed)
    }
}
