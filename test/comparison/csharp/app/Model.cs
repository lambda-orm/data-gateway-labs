// The entities of TPC-H, the same for the client and for EF Core
public class Region
{
    public int RegionKey { get; set; }
    public string Name { get; set; } = "";
    public string? Remark { get; set; }
}

public class Nation
{
    public int NationKey { get; set; }
    public string Name { get; set; } = "";
    public int RegionKey { get; set; }
    public string? Remark { get; set; }
    public Region Region { get; set; } = null!;
}

public class Part
{
    public int PartKey { get; set; }
    public string Name { get; set; } = "";
    public string Mfgr { get; set; } = "";
    public string Brand { get; set; } = "";
    public string Type { get; set; } = "";
    public int PartSize { get; set; }
    public string Container { get; set; } = "";
    public double RetailPrice { get; set; }
    public string Remark { get; set; } = "";
}

public class Supplier
{
    public int SuppKey { get; set; }
    public string Name { get; set; } = "";
    public string Address { get; set; } = "";
    public int NationKey { get; set; }
    public string Phone { get; set; } = "";
    public double AcctBal { get; set; }
    public string Remark { get; set; } = "";
    public Nation Nation { get; set; } = null!;
    public List<LineItem> LineItems { get; set; } = [];
}

public class Customer
{
    public int CustKey { get; set; }
    public string Name { get; set; } = "";
    public string Address { get; set; } = "";
    public int NationKey { get; set; }
    public string Phone { get; set; } = "";
    public double AcctBal { get; set; }
    public string MktSegment { get; set; } = "";
    public string Remark { get; set; } = "";
    public Nation Nation { get; set; } = null!;
    public List<Order> Orders { get; set; } = [];
}

public class Order
{
    public int OrderKey { get; set; }
    public int CustKey { get; set; }
    public string OrderStatus { get; set; } = "";
    public double TotalPrice { get; set; }
    public DateTime OrderDate { get; set; }
    public string OrderPriority { get; set; } = "";
    public string Clerk { get; set; } = "";
    public int ShipPriority { get; set; }
    public string Remark { get; set; } = "";
    public Customer Customer { get; set; } = null!;
    public List<LineItem> LineItems { get; set; } = [];
}

public class LineItem
{
    public int OrderKey { get; set; }
    public int PartKey { get; set; }
    public int SuppKey { get; set; }
    public int LineNumber { get; set; }
    public double Quantity { get; set; }
    public double ExtendedPrice { get; set; }
    public double Discount { get; set; }
    public double Tax { get; set; }
    public string ReturnFlag { get; set; } = "";
    public string LineStatus { get; set; } = "";
    public DateTime ShipDate { get; set; }
    public DateTime CommitDate { get; set; }
    public DateTime ReceiptDate { get; set; }
    public string ShipInstruct { get; set; } = "";
    public string ShipMode { get; set; } = "";
    public string Remark { get; set; } = "";
    public Order Order { get; set; } = null!;
    public Part Part { get; set; } = null!;
    public Supplier Supplier { get; set; } = null!;
}

// the rows that are not entities
public record LinePrice(int OrderKey, int LineNumber, double ExtendedPrice);
public record LineDetail(int OrderKey, int LineNumber, DateTime OrderDate, string Customer, string Nation, string Part, string Supplier, double ExtendedPrice);
public record TopOrder(int OrderKey, DateTime OrderDate, int ShipPriority, double Revenue);
public record Pricing(string ReturnFlag, string LineStatus, double SumQty, double SumBase, double SumDisc, double SumCharge, double AvgQty,
    double AvgPrice, double AvgDisc, int Orders);
public record NationTotal(string Name, int Lines, double Total);
public record CustomerTotal(int CustKey, int Orders, double Total);
public record StatusTotal(string Status, int Orders, double Total);
public record PartLine(int LineNumber, string Part, double Quantity, double ExtendedPrice);

/// <summary>What says that the rows are the right ones: a value of each level</summary>
public static class Value
{
    static int RegionOf(Nation nation) => nation.Region.RegionKey;
    static double Lines(Order o) => o.LineItems.Sum(l => l.ExtendedPrice);

    public static double Of(Order o) => o.TotalPrice;
    public static double Of(LineItem l) => l.ExtendedPrice;
    public static double WithCustomer(Order o) => o.TotalPrice + o.Customer.AcctBal;
    public static double WithLines(Order o) => o.TotalPrice + Lines(o);
    public static double Full(Order o) => o.TotalPrice + o.Customer.AcctBal + Lines(o);
    public static double Chain(LineItem l) => l.ExtendedPrice + l.Order.TotalPrice + l.Order.Customer.AcctBal + RegionOf(l.Order.Customer.Nation)
        + l.Part.RetailPrice + l.Supplier.AcctBal + RegionOf(l.Supplier.Nation);
    public static double Tree(Customer c) => c.AcctBal + RegionOf(c.Nation)
        + c.Orders.Sum(o => o.TotalPrice + o.LineItems.Sum(l => l.ExtendedPrice + l.Part.RetailPrice + l.Supplier.AcctBal));
    public static double Deep(Supplier s) => s.AcctBal + s.LineItems.Sum(l => l.ExtendedPrice + l.Part.RetailPrice + l.Order.TotalPrice
        + l.Order.Customer.AcctBal + RegionOf(l.Order.Customer.Nation));
}
