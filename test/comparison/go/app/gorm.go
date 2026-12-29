package main

import (
	"context"
	"fmt"
	"os"
	"strings"
	"sync/atomic"

	"gorm.io/driver/postgres"
	"gorm.io/gorm"
	"gorm.io/gorm/logger"
)

// GORM on pgx, that keeps its statements prepared. The relations to one are read with a JOIN (Joins), and the ones to many
// with another statement (Preload)
type gormReader struct {
	db         *gorm.DB
	statements atomic.Int64
}

const (
	net       = "l_extendedprice * (1 - l_discount)"
	order     = "JOIN orders ON o_orderkey = l_orderkey"
	customer  = "JOIN customer ON c_custkey = o_custkey"
	part      = "JOIN part ON p_partkey = l_partkey"
	supplier  = "JOIN supplier ON s_suppkey = l_suppkey"
	byLine    = "l_orderkey, l_linenumber"
	orderPath = "Order.Customer.Nation.Region"
)

func openGorm(context.Context) (reader, error) {
	db, err := gorm.Open(postgres.Open(os.Getenv("DATABASE_URL")), &gorm.Config{Logger: logger.Discard})
	if err != nil {
		return nil, err
	}
	pool, err := db.DB()
	if err != nil {
		return nil, err
	}
	pool.SetMaxOpenConns(10)
	pool.SetMaxIdleConns(10)
	r := &gormReader{db: db}
	count := func(*gorm.DB) { r.statements.Add(1) }
	if err := db.Callback().Query().Before("gorm:query").Register("count", count); err != nil {
		return nil, err
	}
	return r, db.Callback().Row().Before("gorm:row").Register("count", count)
}

// all the relations to one of a path: Order, Order.Customer, Order.Customer.Nation…
func joins(db *gorm.DB, path string) *gorm.DB {
	names := strings.Split(path, ".")
	for i := range names {
		db = db.Joins(strings.Join(names[:i+1], "."))
	}
	return db
}

func find[T any](db *gorm.DB, value func(*T) float64) (result, error) {
	var found []T
	err := db.Find(&found).Error
	return use(found, value), err
}

func scan[T any](db *gorm.DB, value func(*T) float64) (result, error) {
	var found []T
	err := db.Scan(&found).Error
	return use(found, value), err
}

func (r *gormReader) read(ctx context.Context, q *query, key int) (result, error) {
	db := r.db.WithContext(ctx)
	lines, data := db.Model(&LineItem{}), q.Data
	switch q.Shape {
	case "find":
		var found Order
		err := db.First(&found, key).Error
		return result{Rows: 1, Checksum: found.TotalPrice}, err
	case "line":
		return find(db.Order(byLine).Limit(q.Size), lineValue)
	case "stream":
		return r.stream(db, q)
	case "price":
		return scan(lines.Select("l_orderkey AS order_key, l_linenumber AS line_number, l_extendedprice AS extended_price").Order(byLine).Limit(q.Size), priceValue)
	case "order":
		return find(db.Where("o_custkey = ?", key).Order("o_orderdate DESC, o_orderkey").Limit(q.Size), orderValue)
	case "orderCustomer":
		return find(db.Joins("Customer").Where("o_orderkey <= ?", data["last"]), orderCustomerValue)
	case "orderLines":
		db = db.Where("o_orderkey <= ?", data["last"])
		if !strings.HasPrefix(q.ID, "include.lazy/") {
			return find(db.Preload("LineItems"), orderLinesValue)
		}
		// it has no lazy relations: the program asks for the lines of each order
		var orders []Order
		if err := db.Find(&orders).Error; err != nil {
			return result{}, err
		}
		for i := range orders {
			if err := r.db.WithContext(ctx).Where("l_orderkey = ?", orders[i].OrderKey).Find(&orders[i].LineItems).Error; err != nil {
				return result{}, err
			}
		}
		return use(orders, orderLinesValue), nil
	case "orderFull":
		return find(db.Joins("Customer").Preload("LineItems").Where("o_orderkey = ?", key), orderFullValue)
	case "chain":
		return find(joins(joins(db, orderPath).Joins("Part"), "Supplier.Nation.Region").Where("l_orderkey <= ?", data["last"]), chainValue)
	case "tree":
		if key != 0 {
			db = db.Where("c_custkey = ?", key)
		} else {
			db = db.Where("c_custkey <= ?", data["last"])
		}
		return find(joins(db, "Nation.Region").Preload("Orders.LineItems", func(db *gorm.DB) *gorm.DB { return db.Joins("Part").Joins("Supplier") }), treeValue)
	case "deep":
		return find(db.Where("s_suppkey <= ?", data["last"]).
			Preload("LineItems", func(db *gorm.DB) *gorm.DB { return joins(db, orderPath).Joins("Part") }), deepValue)
	case "detail":
		db = lines.Joins(order).Joins(customer).Joins("JOIN nation ON n_nationkey = c_nationkey").Joins(part).Joins(supplier).
			Select("l_orderkey AS order_key, l_linenumber AS line_number, o_orderdate AS order_date, c_name AS customer, n_name AS nation, " +
				"p_name AS part, s_name AS supplier, l_extendedprice AS extended_price")
		if last, ok := data["last"]; ok {
			return scan(db.Where("l_orderkey <= ?", last), detailValue)
		}
		return scan(db.Where("o_orderdate >= ? AND o_orderdate < ? AND c_mktsegment = ? AND p_brand = ?", data["from"], data["until"],
			data["segment"], data["brand"]), detailValue)
	case "top":
		return scan(lines.Joins(order).Joins(customer).
			Select("l_orderkey AS order_key, o_orderdate AS order_date, o_shippriority AS ship_priority, SUM("+net+") AS revenue").
			Where("c_mktsegment = ? AND o_orderdate < ? AND l_shipdate > ?", data["segment"], data["day"], data["day"]).
			Group("l_orderkey, o_orderdate, o_shippriority").Order("revenue DESC, o_orderdate").Limit(q.Size), topValue)
	case "pricing":
		return scan(lines.Select("l_returnflag AS return_flag, l_linestatus AS line_status, SUM(l_quantity) AS sum_qty, SUM(l_extendedprice) AS sum_base, "+
			"SUM("+net+") AS sum_disc, SUM("+net+" * (1 + l_tax)) AS sum_charge, AVG(l_quantity) AS avg_qty, AVG(l_extendedprice) AS avg_price, "+
			"AVG(l_discount) AS avg_disc, COUNT(*) AS orders").Where("l_shipdate <= ?", data["until"]).
			Group("l_returnflag, l_linestatus").Order("l_returnflag, l_linestatus"), pricingValue)
	case "nation":
		return scan(lines.Joins(order).Joins(supplier).Joins("JOIN nation ON n_nationkey = s_nationkey").Joins("JOIN region ON r_regionkey = n_regionkey").
			Select("n_name AS name, COUNT(*) AS lines, SUM("+net+") AS total").
			Where("o_orderdate >= ? AND o_orderdate < ? AND r_name = ?", data["from"], data["until"], data["region"]).
			Group("n_name").Order("n_name"), nationValue)
	case "customerTotal":
		return scan(db.Model(&Order{}).Select("o_custkey AS cust_key, COUNT(*) AS orders, SUM(o_totalprice) AS total").Group("o_custkey").
			Having("COUNT(*) >= ?", data["least"]), customerValue)
	case "status":
		return scan(db.Model(&Order{}).Select("o_orderstatus AS status, COUNT(*) AS orders, SUM(o_totalprice) AS total").Where("o_custkey = ?", key).
			Group("o_orderstatus"), statusValue)
	case "partLine":
		return scan(lines.Joins(part).Select("l_linenumber AS line_number, p_name AS part, l_quantity AS quantity, l_extendedprice AS extended_price").
			Where("l_orderkey = ?", key), partLineValue)
	}
	return result{}, fmt.Errorf("no shape %s", q.Shape)
}

func (r *gormReader) stream(db *gorm.DB, q *query) (all result, err error) {
	rows, err := db.Model(&LineItem{}).Order(byLine).Limit(q.Size).Rows()
	if err != nil {
		return all, err
	}
	defer rows.Close()
	for rows.Next() {
		var line LineItem
		if err := db.ScanRows(rows, &line); err != nil {
			return all, err
		}
		all.add(result{Rows: 1, Checksum: line.ExtendedPrice})
	}
	return all, rows.Err()
}

func (r *gormReader) trips() int64 { return r.statements.Load() }

func (r *gormReader) close() {
	if pool, err := r.db.DB(); err == nil {
		pool.Close()
	}
}
