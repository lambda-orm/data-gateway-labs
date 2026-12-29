package main

import "time"

// The entities of TPC-H, the same for the client (json) and for GORM (gorm)

type Region struct {
	RegionKey int    `json:"regionKey" gorm:"column:r_regionkey;primaryKey"`
	Name      string `json:"name" gorm:"column:r_name"`
	Remark    string `json:"remark" gorm:"column:r_comment"`
}

type Nation struct {
	NationKey int     `json:"nationKey" gorm:"column:n_nationkey;primaryKey"`
	Name      string  `json:"name" gorm:"column:n_name"`
	RegionKey int     `json:"regionKey" gorm:"column:n_regionkey"`
	Remark    string  `json:"remark" gorm:"column:n_comment"`
	Region    *Region `json:"region" gorm:"foreignKey:RegionKey;references:RegionKey"`
}

type Part struct {
	PartKey     int     `json:"partKey" gorm:"column:p_partkey;primaryKey"`
	Name        string  `json:"name" gorm:"column:p_name"`
	Mfgr        string  `json:"mfgr" gorm:"column:p_mfgr"`
	Brand       string  `json:"brand" gorm:"column:p_brand"`
	Type        string  `json:"type" gorm:"column:p_type"`
	PartSize    int     `json:"partSize" gorm:"column:p_size"`
	Container   string  `json:"container" gorm:"column:p_container"`
	RetailPrice float64 `json:"retailPrice" gorm:"column:p_retailprice"`
	Remark      string  `json:"remark" gorm:"column:p_comment"`
}

type Supplier struct {
	SuppKey   int        `json:"suppKey" gorm:"column:s_suppkey;primaryKey"`
	Name      string     `json:"name" gorm:"column:s_name"`
	Address   string     `json:"address" gorm:"column:s_address"`
	NationKey int        `json:"nationKey" gorm:"column:s_nationkey"`
	Phone     string     `json:"phone" gorm:"column:s_phone"`
	AcctBal   float64    `json:"acctBal" gorm:"column:s_acctbal"`
	Remark    string     `json:"remark" gorm:"column:s_comment"`
	Nation    *Nation    `json:"nation" gorm:"foreignKey:NationKey;references:NationKey"`
	LineItems []LineItem `json:"lineItems" gorm:"foreignKey:SuppKey;references:SuppKey"`
}

type Customer struct {
	CustKey    int     `json:"custKey" gorm:"column:c_custkey;primaryKey"`
	Name       string  `json:"name" gorm:"column:c_name"`
	Address    string  `json:"address" gorm:"column:c_address"`
	NationKey  int     `json:"nationKey" gorm:"column:c_nationkey"`
	Phone      string  `json:"phone" gorm:"column:c_phone"`
	AcctBal    float64 `json:"acctBal" gorm:"column:c_acctbal"`
	MktSegment string  `json:"mktSegment" gorm:"column:c_mktsegment"`
	Remark     string  `json:"remark" gorm:"column:c_comment"`
	Nation     *Nation `json:"nation" gorm:"foreignKey:NationKey;references:NationKey"`
	Orders     []Order `json:"orders" gorm:"foreignKey:CustKey;references:CustKey"`
}

type Order struct {
	OrderKey      int        `json:"orderKey" gorm:"column:o_orderkey;primaryKey"`
	CustKey       int        `json:"custKey" gorm:"column:o_custkey"`
	OrderStatus   string     `json:"orderStatus" gorm:"column:o_orderstatus"`
	TotalPrice    float64    `json:"totalPrice" gorm:"column:o_totalprice"`
	OrderDate     time.Time  `json:"orderDate" gorm:"column:o_orderdate"`
	OrderPriority string     `json:"orderPriority" gorm:"column:o_orderpriority"`
	Clerk         string     `json:"clerk" gorm:"column:o_clerk"`
	ShipPriority  int        `json:"shipPriority" gorm:"column:o_shippriority"`
	Remark        string     `json:"remark" gorm:"column:o_comment"`
	Customer      *Customer  `json:"customer" gorm:"foreignKey:CustKey;references:CustKey"`
	LineItems     []LineItem `json:"lineItems" gorm:"foreignKey:OrderKey;references:OrderKey"`
}

type LineItem struct {
	OrderKey      int       `json:"orderKey" gorm:"column:l_orderkey;primaryKey"`
	PartKey       int       `json:"partKey" gorm:"column:l_partkey"`
	SuppKey       int       `json:"suppKey" gorm:"column:l_suppkey"`
	LineNumber    int       `json:"lineNumber" gorm:"column:l_linenumber;primaryKey"`
	Quantity      float64   `json:"quantity" gorm:"column:l_quantity"`
	ExtendedPrice float64   `json:"extendedPrice" gorm:"column:l_extendedprice"`
	Discount      float64   `json:"discount" gorm:"column:l_discount"`
	Tax           float64   `json:"tax" gorm:"column:l_tax"`
	ReturnFlag    string    `json:"returnFlag" gorm:"column:l_returnflag"`
	LineStatus    string    `json:"lineStatus" gorm:"column:l_linestatus"`
	ShipDate      time.Time `json:"shipDate" gorm:"column:l_shipdate"`
	CommitDate    time.Time `json:"commitDate" gorm:"column:l_commitdate"`
	ReceiptDate   time.Time `json:"receiptDate" gorm:"column:l_receiptdate"`
	ShipInstruct  string    `json:"shipInstruct" gorm:"column:l_shipinstruct"`
	ShipMode      string    `json:"shipMode" gorm:"column:l_shipmode"`
	Remark        string    `json:"remark" gorm:"column:l_comment"`
	Order         *Order    `json:"order" gorm:"foreignKey:OrderKey;references:OrderKey"`
	Part          *Part     `json:"part" gorm:"foreignKey:PartKey;references:PartKey"`
	Supplier      *Supplier `json:"supplier" gorm:"foreignKey:SuppKey;references:SuppKey"`
}

func (Region) TableName() string   { return "region" }
func (Nation) TableName() string   { return "nation" }
func (Part) TableName() string     { return "part" }
func (Supplier) TableName() string { return "supplier" }
func (Customer) TableName() string { return "customer" }
func (Order) TableName() string    { return "orders" }
func (LineItem) TableName() string { return "lineitem" }

// The rows that are not entities: GORM reads order_key into OrderKey

type LinePrice struct {
	OrderKey      int     `json:"orderKey"`
	LineNumber    int     `json:"lineNumber"`
	ExtendedPrice float64 `json:"extendedPrice"`
}

type LineDetail struct {
	OrderKey      int       `json:"orderKey"`
	LineNumber    int       `json:"lineNumber"`
	OrderDate     time.Time `json:"orderDate"`
	Customer      string    `json:"customer"`
	Nation        string    `json:"nation"`
	Part          string    `json:"part"`
	Supplier      string    `json:"supplier"`
	ExtendedPrice float64   `json:"extendedPrice"`
}

type TopOrder struct {
	OrderKey     int       `json:"orderKey"`
	OrderDate    time.Time `json:"orderDate"`
	ShipPriority int       `json:"shipPriority"`
	Revenue      float64   `json:"revenue"`
}

type Pricing struct {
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

type NationTotal struct {
	Name  string  `json:"name"`
	Lines int     `json:"lines"`
	Total float64 `json:"total"`
}

type CustomerTotal struct {
	CustKey int     `json:"custKey"`
	Orders  int     `json:"orders"`
	Total   float64 `json:"total"`
}

type StatusTotal struct {
	Status string  `json:"status"`
	Orders int     `json:"orders"`
	Total  float64 `json:"total"`
}

type PartLine struct {
	LineNumber    int     `json:"lineNumber"`
	Part          string  `json:"part"`
	Quantity      float64 `json:"quantity"`
	ExtendedPrice float64 `json:"extendedPrice"`
}

// What says that the rows are the right ones: a value of each level

func region(n *Nation) float64 { return float64(n.Region.RegionKey) }

func sumLines(o *Order) (sum float64) {
	for i := range o.LineItems {
		sum += o.LineItems[i].ExtendedPrice
	}
	return sum
}

func orderValue(o *Order) float64         { return o.TotalPrice }
func orderCustomerValue(o *Order) float64 { return o.TotalPrice + o.Customer.AcctBal }
func orderLinesValue(o *Order) float64    { return o.TotalPrice + sumLines(o) }
func orderFullValue(o *Order) float64     { return o.TotalPrice + o.Customer.AcctBal + sumLines(o) }
func lineValue(l *LineItem) float64       { return l.ExtendedPrice }

func chainValue(l *LineItem) float64 {
	return l.ExtendedPrice + l.Order.TotalPrice + l.Order.Customer.AcctBal + region(l.Order.Customer.Nation) + l.Part.RetailPrice +
		l.Supplier.AcctBal + region(l.Supplier.Nation)
}

func treeValue(c *Customer) float64 {
	sum := c.AcctBal + region(c.Nation)
	for i := range c.Orders {
		o := &c.Orders[i]
		sum += o.TotalPrice
		for j := range o.LineItems {
			l := &o.LineItems[j]
			sum += l.ExtendedPrice + l.Part.RetailPrice + l.Supplier.AcctBal
		}
	}
	return sum
}

func deepValue(s *Supplier) float64 {
	sum := s.AcctBal
	for i := range s.LineItems {
		l := &s.LineItems[i]
		sum += l.ExtendedPrice + l.Part.RetailPrice + l.Order.TotalPrice + l.Order.Customer.AcctBal + region(l.Order.Customer.Nation)
	}
	return sum
}

func priceValue(l *LinePrice) float64        { return l.ExtendedPrice }
func detailValue(l *LineDetail) float64      { return l.ExtendedPrice }
func topValue(t *TopOrder) float64           { return t.Revenue }
func pricingValue(p *Pricing) float64        { return p.SumCharge }
func nationValue(n *NationTotal) float64     { return n.Total + float64(n.Lines) }
func customerValue(c *CustomerTotal) float64 { return c.Total + float64(c.Orders) }
func statusValue(s *StatusTotal) float64     { return s.Total + float64(s.Orders) }
func partLineValue(l *PartLine) float64      { return l.ExtendedPrice }

func use[T any](rows []T, value func(*T) float64) result {
	r := result{Rows: len(rows)}
	for i := range rows {
		r.Checksum += value(&rows[i])
	}
	return r
}
