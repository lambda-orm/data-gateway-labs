// Runs one query of raw/cases.json (the variable CASE): each execution reads its rows into structs, and writes its time,
// its rows and a checksum. The last line has the memory and the CPU of the whole process.
package main

import (
	"context"
	"encoding/json"
	"errors"
	"log"
	"os"
	"regexp"
	"strconv"
	"time"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"
)

const raw = "/results/raw"

type lineItem struct {
	OrderKey      int       `json:"orderKey"`
	PartKey       int       `json:"partKey"`
	SuppKey       int       `json:"suppKey"`
	LineNumber    int       `json:"lineNumber"`
	Quantity      float64   `json:"quantity"`
	ExtendedPrice float64   `json:"extendedPrice"`
	Discount      float64   `json:"discount"`
	Tax           float64   `json:"tax"`
	ReturnFlag    string    `json:"returnFlag"`
	LineStatus    string    `json:"lineStatus"`
	ShipDate      time.Time `json:"shipDate"`
	CommitDate    time.Time `json:"commitDate"`
	ReceiptDate   time.Time `json:"receiptDate"`
	ShipInstruct  string    `json:"shipInstruct"`
	ShipMode      string    `json:"shipMode"`
	Remark        string    `json:"remark"`
	Order         *order    `json:"order"`
	Part          *part     `json:"part"`
	Supplier      *supplier `json:"supplier"`
}

type linePrice struct {
	OrderKey      int     `json:"orderKey"`
	LineNumber    int     `json:"lineNumber"`
	ExtendedPrice float64 `json:"extendedPrice"`
}

type customer struct {
	CustKey    int     `json:"custKey"`
	Name       string  `json:"name"`
	Address    string  `json:"address"`
	NationKey  int     `json:"nationKey"`
	Phone      string  `json:"phone"`
	AcctBal    float64 `json:"acctBal"`
	MktSegment string  `json:"mktSegment"`
	Remark     string  `json:"remark"`
	Nation     *nation `json:"nation"`
	Orders     []order `json:"orders"`
}

type order struct {
	OrderKey      int        `json:"orderKey"`
	CustKey       int        `json:"custKey"`
	OrderStatus   string     `json:"orderStatus"`
	TotalPrice    float64    `json:"totalPrice"`
	OrderDate     time.Time  `json:"orderDate"`
	OrderPriority string     `json:"orderPriority"`
	Clerk         string     `json:"clerk"`
	ShipPriority  int        `json:"shipPriority"`
	Remark        string     `json:"remark"`
	Customer      *customer  `json:"customer"`
	LineItems     []lineItem `json:"lineItems"`
}

type region struct {
	RegionKey int    `json:"regionKey"`
	Name      string `json:"name"`
	Remark    string `json:"remark"`
}

type nation struct {
	NationKey int     `json:"nationKey"`
	Name      string  `json:"name"`
	RegionKey int     `json:"regionKey"`
	Remark    string  `json:"remark"`
	Region    *region `json:"region"`
}

type part struct {
	PartKey     int     `json:"partKey"`
	Name        string  `json:"name"`
	Mfgr        string  `json:"mfgr"`
	Brand       string  `json:"brand"`
	Type        string  `json:"type"`
	PartSize    int     `json:"partSize"`
	Container   string  `json:"container"`
	RetailPrice float64 `json:"retailPrice"`
	Remark      string  `json:"remark"`
}

type supplier struct {
	SuppKey   int     `json:"suppKey"`
	Name      string  `json:"name"`
	Address   string  `json:"address"`
	NationKey int     `json:"nationKey"`
	Phone     string  `json:"phone"`
	AcctBal   float64 `json:"acctBal"`
	Remark    string  `json:"remark"`
	Nation    *nation `json:"nation"`
}

// a row where the flat line and the chain of its relations are the same type, with another checksum
type chain struct{ lineItem }

// the same for a customer with its tree
type tree struct{ customer }

// the rows with only some columns, or with the totals of a relation
type named struct {
	Name   string `json:"name"`
	Region *named `json:"region"`
}

type group struct {
	Name  string  `json:"name"`
	Lines int     `json:"lines"`
	Total float64 `json:"total"`
}

type briefCustomer struct {
	Name    string  `json:"name"`
	AcctBal float64 `json:"acctBal"`
	Nation  named   `json:"nation"`
	Orders  []struct {
		OrderDate  time.Time `json:"orderDate"`
		TotalPrice float64   `json:"totalPrice"`
		LineItems  []struct {
			Quantity      float64 `json:"quantity"`
			ExtendedPrice float64 `json:"extendedPrice"`
			Part          named   `json:"part"`
			Supplier      named   `json:"supplier"`
		} `json:"lineItems"`
	} `json:"orders"`
}

type customerYears struct {
	CustKey int    `json:"custKey"`
	Name    string `json:"name"`
	Orders  []struct {
		Year   int     `json:"year"`
		Orders int     `json:"orders"`
		Total  float64 `json:"total"`
	} `json:"orders"`
}

type customerModes struct {
	CustKey int    `json:"custKey"`
	Name    string `json:"name"`
	Orders  []struct {
		OrderKey   int     `json:"orderKey"`
		TotalPrice float64 `json:"totalPrice"`
		LineItems  []group `json:"lineItems"`
	} `json:"orders"`
}

type supplierBrands struct {
	SuppKey   int     `json:"suppKey"`
	Name      string  `json:"name"`
	Nation    named   `json:"nation"`
	LineItems []group `json:"lineItems"`
}

type regionTotals struct {
	Name    string `json:"name"`
	Nations []struct {
		Name      string  `json:"name"`
		Customers []group `json:"customers"`
		Suppliers []group `json:"suppliers"`
	} `json:"nations"`
}

type pricing struct {
	ReturnFlag string  `json:"returnFlag"`
	LineStatus string  `json:"lineStatus"`
	SumQty     float64 `json:"sumQty"`
	SumBase    float64 `json:"sumBase"`
	SumDisc    float64 `json:"sumDisc"`
	SumCharge  float64 `json:"sumCharge"`
	AvgQty     float64 `json:"avgQty"`
	AvgPrice   float64 `json:"avgPrice"`
	AvgDisc    float64 `json:"avgDisc"`
	Orders     int     `json:"orders"`
}

func (l lineItem) value() float64  { return l.ExtendedPrice }
func (l linePrice) value() float64 { return l.ExtendedPrice }
func (p pricing) value() float64   { return p.SumCharge }
func (o order) value() float64 {
	sum := o.Customer.AcctBal
	for _, l := range o.LineItems {
		sum += l.ExtendedPrice
	}
	return sum
}


func (c chain) value() float64 {
	return c.ExtendedPrice + c.Order.TotalPrice + c.Order.Customer.AcctBal + float64(c.Order.Customer.Nation.Region.RegionKey) +
		c.Part.RetailPrice + c.Supplier.AcctBal + float64(c.Supplier.Nation.Region.RegionKey)
}
func (c tree) value() float64 {
	sum := c.AcctBal
	if c.Nation != nil {
		sum += float64(c.Nation.Region.RegionKey)
	}
	for i := range c.Orders {
		sum += c.Orders[i].TotalPrice
		for j := range c.Orders[i].LineItems {
			l := &c.Orders[i].LineItems[j]
			sum += l.ExtendedPrice
			if l.Part != nil {
				sum += l.Part.RetailPrice + l.Supplier.AcctBal
			}
		}
	}
	return sum
}
func (c briefCustomer) value() float64 {
	sum := c.AcctBal
	for _, o := range c.Orders {
		sum += o.TotalPrice
		for _, l := range o.LineItems {
			sum += l.ExtendedPrice
		}
	}
	return sum
}
func groups(rows []group) (sum float64) {
	for _, g := range rows {
		sum += float64(g.Lines) + g.Total
	}
	return sum
}
func (c customerYears) value() (sum float64) {
	for _, o := range c.Orders {
		sum += float64(o.Orders) + o.Total
	}
	return sum
}
func (c customerModes) value() (sum float64) {
	for _, o := range c.Orders {
		sum += o.TotalPrice + groups(o.LineItems)
	}
	return sum
}
func (s supplierBrands) value() float64 { return groups(s.LineItems) }
func (r regionTotals) value() (sum float64) {
	for _, n := range r.Nations {
		sum += groups(n.Customers) + groups(n.Suppliers)
	}
	return sum
}

type testCase struct {
	ID        string         `json:"id"`
	Shape     string         `json:"shape"`
	Operation string         `json:"operation"`
	Query     string         `json:"query"`
	Data      map[string]any `json:"data"`
	Repeat    int            `json:"repeat"`
}

type problem struct {
	Code    string `json:"code"`
	Message string `json:"message"`
}

type line struct {
	ID       string   `json:"id"`
	Run      int      `json:"run"`
	Ms       float64  `json:"ms"`
	FirstMs  *float64 `json:"firstMs"`
	Rows     int      `json:"rows"`
	Checksum float64  `json:"checksum"`
	Error    *problem `json:"error"`
}

func millis(start time.Time) float64 { return float64(time.Since(start).Microseconds()) / 1000 }

func read[T interface{ value() float64 }](ctx context.Context, client *gateway.Client, c testCase, l *line, start time.Time) error {
	take := func(rows []T) {
		if l.FirstMs == nil {
			ms := millis(start)
			l.FirstMs = &ms
		}
		l.Rows += len(rows)
		for i := range rows {
			l.Checksum += rows[i].value()
		}
	}
	if c.Operation != "stream" {
		rows, err := gateway.ExecuteInto[[]T](ctx, client, c.Query, c.Data, nil)
		if err == nil {
			take(rows)
		}
		return err
	}
	stream, err := client.Stream(ctx, c.Query, c.Data, nil)
	if err != nil {
		return err
	}
	defer stream.Close()
	for stream.Next() {
		var rows []T
		if err := stream.Decode(&rows); err != nil {
			return err
		}
		take(rows)
	}
	return stream.Err()
}

func execute(ctx context.Context, client *gateway.Client, c testCase) line {
	l := line{ID: c.ID}
	start := time.Now()
	var err error
	switch c.Shape {
	case "flat":
		err = read[lineItem](ctx, client, c, &l, start)
	case "narrow":
		err = read[linePrice](ctx, client, c, &l, start)
	case "nested":
		err = read[order](ctx, client, c, &l, start)
	case "chain":
		err = read[chain](ctx, client, c, &l, start)
	case "tree":
		err = read[tree](ctx, client, c, &l, start)
	case "brief":
		err = read[briefCustomer](ctx, client, c, &l, start)
	case "years":
		err = read[customerYears](ctx, client, c, &l, start)
	case "modes":
		err = read[customerModes](ctx, client, c, &l, start)
	case "brands":
		err = read[supplierBrands](ctx, client, c, &l, start)
	case "regions":
		err = read[regionTotals](ctx, client, c, &l, start)
	default:
		err = read[pricing](ctx, client, c, &l, start)
	}
	l.Ms = millis(start)
	if err != nil {
		l.Error = &problem{Code: "unknown", Message: err.Error()}
		var e *gateway.Error
		if errors.As(err, &e) {
			l.Error.Code = string(e.Code)
		}
	}
	return l
}

func number(path, pattern string) float64 {
	text, err := os.ReadFile(path)
	check(err)
	n, err := strconv.ParseFloat(regexp.MustCompile(pattern).FindStringSubmatch(string(text))[1], 64)
	check(err)
	return n
}

func check(err error) {
	if err != nil {
		log.Fatal(err)
	}
}

func main() {
	ctx := context.Background()
	text, err := os.ReadFile(raw + "/cases.json")
	check(err)
	var cases []testCase
	check(json.Unmarshal(text, &cases))
	var c testCase
	for _, c = range cases {
		if c.ID == os.Getenv("CASE") {
			break
		}
	}
	client, err := gateway.Connect(ctx, os.Getenv("DATA_GATEWAY_URL"),
		gateway.WithAPIKey(os.Getenv("DATA_GATEWAY_API_KEY")), gateway.WithTimeout(10*time.Minute))
	check(err)
	defer client.Close()
	file, err := os.OpenFile(raw+"/results.jsonl", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o644)
	check(err)
	defer file.Close()
	out := json.NewEncoder(file)

	start := time.Now()
	l := execute(ctx, client, c) // the warm-up
	for run := 1; run <= c.Repeat; run++ {
		if l.Error == nil {
			l = execute(ctx, client, c)
		}
		l.Run = run
		check(out.Encode(l))
		if l.Error != nil {
			break
		}
	}
	check(out.Encode(map[string]any{"id": c.ID, "end": true, "workMs": millis(start),
		"peakKb": number("/proc/self/status", `VmHWM:\s+(\d+)`),
		"cpuMs":  number("/sys/fs/cgroup/cpu.stat", `usage_usec (\d+)`) / 1000}))
}
