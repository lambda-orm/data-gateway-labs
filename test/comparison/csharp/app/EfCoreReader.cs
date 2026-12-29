using System.Data.Common;
using System.Globalization;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.EntityFrameworkCore.Infrastructure;

public class Tpch(DbContextOptions<Tpch> options) : DbContext(options)
{
    public DbSet<Customer> Customers => Set<Customer>();
    public DbSet<Supplier> Suppliers => Set<Supplier>();
    public DbSet<Order> Orders => Set<Order>();
    public DbSet<LineItem> LineItems => Set<LineItem>();

    protected override void OnModelCreating(ModelBuilder model)
    {
        model.Entity<Region>().ToTable("region").HasKey(r => r.RegionKey);
        model.Entity<Nation>().ToTable("nation").HasKey(n => n.NationKey);
        model.Entity<Nation>().HasOne(n => n.Region).WithMany().HasForeignKey(n => n.RegionKey);
        model.Entity<Part>().ToTable("part").HasKey(p => p.PartKey);
        model.Entity<Supplier>().ToTable("supplier").HasKey(s => s.SuppKey);
        model.Entity<Supplier>().HasOne(s => s.Nation).WithMany().HasForeignKey(s => s.NationKey);
        model.Entity<Customer>().ToTable("customer").HasKey(c => c.CustKey);
        model.Entity<Customer>().HasOne(c => c.Nation).WithMany().HasForeignKey(c => c.NationKey);
        model.Entity<Order>().ToTable("orders").HasKey(o => o.OrderKey);
        model.Entity<Order>().HasOne(o => o.Customer).WithMany(c => c.Orders).HasForeignKey(o => o.CustKey);
        model.Entity<LineItem>().ToTable("lineitem").HasKey(l => new { l.OrderKey, l.LineNumber });
        model.Entity<LineItem>().HasOne(l => l.Order).WithMany(o => o.LineItems).HasForeignKey(l => l.OrderKey);
        model.Entity<LineItem>().HasOne(l => l.Part).WithMany().HasForeignKey(l => l.PartKey);
        model.Entity<LineItem>().HasOne(l => l.Supplier).WithMany(s => s.LineItems).HasForeignKey(l => l.SuppKey);
        foreach (var entity in model.Model.GetEntityTypes())
        {
            foreach (var property in entity.GetProperties())
            {
                var name = property.Name switch { "Remark" => "comment", "PartSize" => "size", var other => other.ToLowerInvariant() };
                property.SetColumnName($"{entity.GetTableName()![0]}_{name}");
                if (property.ClrType == typeof(double)) property.SetColumnType("numeric(15,2)");
                if (property.ClrType == typeof(DateTime)) property.SetColumnType("date");
            }
        }
    }
}

/// <summary>Entity Framework Core on Npgsql, with a pool of contexts and without tracking, as its documentation recommends for reads.
/// The includes are the ones by default: one statement with its JOINs</summary>
sealed class EfCoreReader : IReader
{
    sealed class Counter : DbCommandInterceptor
    {
        public long Statements;

        public override InterceptionResult<DbDataReader> ReaderExecuting(DbCommand command, CommandEventData data, InterceptionResult<DbDataReader> result)
        {
            Interlocked.Increment(ref Statements);
            return result;
        }

        public override ValueTask<InterceptionResult<DbDataReader>> ReaderExecutingAsync(DbCommand command, CommandEventData data,
            InterceptionResult<DbDataReader> result, CancellationToken cancel = default)
        {
            Interlocked.Increment(ref Statements);
            return ValueTask.FromResult(result);
        }
    }

    readonly Counter counter = new();
    readonly PooledDbContextFactory<Tpch> contexts;

    EfCoreReader() => contexts = new(new DbContextOptionsBuilder<Tpch>()
        .UseNpgsql(Environment.GetEnvironmentVariable("DATABASE_URL")).UseQueryTrackingBehavior(QueryTrackingBehavior.NoTracking)
        .AddInterceptors(counter).Options);

    public static Task<IReader> Open() => Task.FromResult<IReader>(new EfCoreReader());

    static DateTime Day(Query q, string name) => DateTime.Parse((string)q.Data![name]!, CultureInfo.InvariantCulture);
    static string Text(Query q, string name) => (string)q.Data![name]!;
    static int Last(Query q) => (int)q.Data!["last"]!;

    static async Task<Result> Rows<T>(IQueryable<T> query, Func<T, double> value) => Result.Of(await query.ToListAsync(), value);

    public async Task<Result> Read(Query q, int? key)
    {
        await using var db = await contexts.CreateDbContextAsync();
        var byLine = db.LineItems.OrderBy(l => l.OrderKey).ThenBy(l => l.LineNumber);
        switch (q.Shape)
        {
            case "find":
                return new Result(1, (await db.Orders.SingleAsync(o => o.OrderKey == key)).TotalPrice);
            case "line":
                return await Rows(byLine.Take(q.Size), Value.Of);
            case "stream":
                var all = new Result(0, 0);
                await foreach (var line in byLine.Take(q.Size).AsAsyncEnumerable()) all += new Result(1, line.ExtendedPrice);
                return all;
            case "price":
                return await Rows(byLine.Take(q.Size).Select(l => new LinePrice(l.OrderKey, l.LineNumber, l.ExtendedPrice)), l => l.ExtendedPrice);
            case "order":
                return await Rows(db.Orders.Where(o => o.CustKey == key).OrderByDescending(o => o.OrderDate).ThenBy(o => o.OrderKey).Take(q.Size), Value.Of);
            case "orderCustomer":
                var most = Last(q);
                return await Rows(db.Orders.Where(o => o.OrderKey <= most).Include(o => o.Customer), Value.WithCustomer);
            case "orderLines":
                return await Orders(db, q);
            case "orderFull":
                return await Rows(db.Orders.Where(o => o.OrderKey == key).Include(o => o.Customer).Include(o => o.LineItems), Value.Full);
            case "chain":
                var end = Last(q);
                return await Rows(db.LineItems.Where(l => l.OrderKey <= end).Include(l => l.Order.Customer.Nation.Region).Include(l => l.Part)
                    .Include(l => l.Supplier.Nation.Region), Value.Chain);
            case "tree":
                var limit = key == null ? Last(q) : 0;
                var customers = key == null ? db.Customers.Where(c => c.CustKey <= limit) : db.Customers.Where(c => c.CustKey == key);
                return await Rows(customers.Include(c => c.Nation.Region)
                    .Include(c => c.Orders).ThenInclude(o => o.LineItems).ThenInclude(l => l.Part)
                    .Include(c => c.Orders).ThenInclude(o => o.LineItems).ThenInclude(l => l.Supplier), Value.Tree);
            case "deep":
                var top = Last(q);
                return await Rows(db.Suppliers.Where(s => s.SuppKey <= top).Include(s => s.LineItems).ThenInclude(l => l.Part)
                    .Include(s => s.LineItems).ThenInclude(l => l.Order.Customer.Nation.Region), Value.Deep);
            case "detail":
                return await Rows(Detail(db, q).Select(l => new LineDetail(l.OrderKey, l.LineNumber, l.Order.OrderDate, l.Order.Customer.Name,
                    l.Order.Customer.Nation.Name, l.Part.Name, l.Supplier.Name, l.ExtendedPrice)), l => l.ExtendedPrice);
            case "top":
                var (segment, day) = (Text(q, "segment"), Day(q, "day"));
                return await Rows(db.LineItems.Where(l => l.Order.Customer.MktSegment == segment && l.Order.OrderDate < day && l.ShipDate > day)
                    .GroupBy(l => new { l.OrderKey, l.Order.OrderDate, l.Order.ShipPriority })
                    .Select(g => new { g.Key.OrderKey, g.Key.OrderDate, g.Key.ShipPriority, Revenue = g.Sum(l => l.ExtendedPrice * (1 - l.Discount)) })
                    .OrderByDescending(t => t.Revenue).ThenBy(t => t.OrderDate).Take(q.Size)
                    .Select(t => new TopOrder(t.OrderKey, t.OrderDate, t.ShipPriority, t.Revenue)), t => t.Revenue);
            case "pricing":
                var until = Day(q, "until");
                return await Rows(db.LineItems.Where(l => l.ShipDate <= until).GroupBy(l => new { l.ReturnFlag, l.LineStatus })
                    .OrderBy(g => g.Key.ReturnFlag).ThenBy(g => g.Key.LineStatus)
                    .Select(g => new Pricing(g.Key.ReturnFlag, g.Key.LineStatus, g.Sum(l => l.Quantity), g.Sum(l => l.ExtendedPrice),
                        g.Sum(l => l.ExtendedPrice * (1 - l.Discount)), g.Sum(l => l.ExtendedPrice * (1 - l.Discount) * (1 + l.Tax)),
                        g.Average(l => l.Quantity), g.Average(l => l.ExtendedPrice), g.Average(l => l.Discount), g.Count())), p => p.SumCharge);
            case "nation":
                var (first, next, region) = (Day(q, "from"), Day(q, "until"), Text(q, "region"));
                return await Rows(db.LineItems
                    .Where(l => l.Order.OrderDate >= first && l.Order.OrderDate < next && l.Supplier.Nation.Region.Name == region)
                    .GroupBy(l => l.Supplier.Nation.Name).OrderBy(g => g.Key)
                    .Select(g => new NationTotal(g.Key, g.Count(), g.Sum(l => l.ExtendedPrice * (1 - l.Discount)))), n => n.Total + n.Lines);
            case "customerTotal":
                var least = (int)q.Data!["least"]!;
                return await Rows(db.Orders.GroupBy(o => o.CustKey).Where(g => g.Count() >= least)
                    .Select(g => new CustomerTotal(g.Key, g.Count(), g.Sum(o => o.TotalPrice))), c => c.Total + c.Orders);
            case "status":
                return await Rows(db.Orders.Where(o => o.CustKey == key).GroupBy(o => o.OrderStatus)
                    .Select(g => new StatusTotal(g.Key, g.Count(), g.Sum(o => o.TotalPrice))), s => s.Total + s.Orders);
            case "partLine":
                return await Rows(db.LineItems.Where(l => l.OrderKey == key)
                    .Select(l => new PartLine(l.LineNumber, l.Part.Name, l.Quantity, l.ExtendedPrice)), l => l.ExtendedPrice);
            default:
                throw new ArgumentException(q.Shape);
        }
    }

    static async Task<Result> Orders(Tpch db, Query q)
    {
        var last = Last(q);
        var orders = db.Orders.Where(o => o.OrderKey <= last);
        if (q.Id.StartsWith("include.lazy/"))
        {
            // the lines of each order are asked for when they are used: it needs the tracking
            var found = await orders.AsTracking().ToListAsync();
            foreach (var order in found) await db.Entry(order).Collection(o => o.LineItems).LoadAsync();
            return Result.Of(found, Value.WithLines);
        }
        // it has no batch of lazy relations: AsSplitQuery brings the lines of all the orders with another statement
        return await Rows(q.Id.StartsWith("include.lazy.batch") ? orders.Include(o => o.LineItems).AsSplitQuery() : orders.Include(o => o.LineItems),
            Value.WithLines);
    }

    static IQueryable<LineItem> Detail(Tpch db, Query q)
    {
        if (q.Data!["last"] != null)
        {
            var last = Last(q);
            return db.LineItems.Where(l => l.OrderKey <= last);
        }
        var (from, until, segment, brand) = (Day(q, "from"), Day(q, "until"), Text(q, "segment"), Text(q, "brand"));
        return db.LineItems.Where(l => l.Order.OrderDate >= from && l.Order.OrderDate < until && l.Order.Customer.MktSegment == segment && l.Part.Brand == brand);
    }

    public long Trips => Interlocked.Read(ref counter.Statements);

    public ValueTask DisposeAsync() => ValueTask.CompletedTask;
}
