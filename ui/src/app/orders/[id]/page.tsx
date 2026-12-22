import { MainLayout } from "@/components/layout";
import { PageHeader, StatusBadge } from "@/components/shared";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { ArrowLeft, MapPin, User, Package, ExternalLink } from "lucide-react";
import Link from "next/link";
import { notFound } from "next/navigation";
import { getOmsClient, Order, OrderLine } from "@/services/oms-client";
import { getImsClient } from "@/services/ims-client";
import { OrderDetailClient } from "./order-detail-client";

interface OrderDetailPageProps {
  params: Promise<{ id: string }>;
}

/**
 * Looks up the item ID for each SKU so order lines can link to their item pages. The lookups run in parallel. A SKU whose item
 * can't be found is simply left out of the result, and that line shows its SKU without a link.
 */
async function findItemIdsBySku(skus: string[]): Promise<Record<string, number>> {
  const imsClient = getImsClient();

  const itemIdsBySku: Record<string, number> = {};

  const lookUpOneSku = async (sku: string) => {
    try {
      const item = await imsClient.getItemBySku(sku);

      if (item) {
        itemIdsBySku[sku] = item.id;
      }
    } catch {
      // Item not found for this SKU - leave unmapped
    }
  };

  await Promise.all(skus.map(lookUpOneSku));

  return itemIdsBySku;
}

function formatDollars(amount: number): string {
  return `$${amount.toFixed(2)}`;
}

export default async function OrderDetailPage({ params }: OrderDetailPageProps) {
  const { id } = await params;
  const orderId = parseInt(id, 10);

  if (isNaN(orderId)) {
    notFound();
  }

  const omsClient = getOmsClient();

  let order;
  let orderLines;

  try {
    order = await omsClient.getOrder(orderId);
    orderLines = await omsClient.getOrderLines(orderId);
  } catch {
    notFound();
  }

  const uniqueSkus = [...new Set(orderLines.map((line) => line.sku))];

  const itemIdsBySku = await findItemIdsBySku(uniqueSkus);

  return (
    <MainLayout>
      <PageHeader title={`Order #${order.id}`} description={`External ID: ${order.externalOrderId}`}>
        <Button variant="outline" asChild>
          <Link href="/orders">
            <ArrowLeft className="h-4 w-4 mr-2" />
            Back to Orders
          </Link>
        </Button>
      </PageHeader>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Main Content */}
        <div className="lg:col-span-2 space-y-6">
          {/* Order Info */}
          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <CardTitle className="flex items-center gap-2">
                <Package className="h-5 w-5" />
                Order Details
              </CardTitle>
              <StatusBadge status={order.status} />
            </CardHeader>
            <CardContent>
              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <div className="text-sm text-muted-foreground">Order ID</div>
                  <div className="font-mono">#{order.id}</div>
                </div>
                <div>
                  <div className="text-sm text-muted-foreground">External ID</div>
                  <div className="font-mono">{order.externalOrderId}</div>
                </div>
                <div>
                  <div className="text-sm text-muted-foreground">Created</div>
                  <div>{new Date(order.createdAt).toLocaleString()}</div>
                </div>
                <div>
                  <div className="text-sm text-muted-foreground">Updated</div>
                  <div>{new Date(order.updatedAt).toLocaleString()}</div>
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Order Lines</CardTitle>
            </CardHeader>
            <CardContent className="p-0">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>SKU</TableHead>
                    <TableHead className="text-right">Quantity</TableHead>
                    <TableHead className="text-right">Unit Price</TableHead>
                    <TableHead className="text-right">Total</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {orderLines.map((line) => (
                    <OrderLineRow key={line.id} line={line} itemId={itemIdsBySku[line.sku]} />
                  ))}
                </TableBody>
              </Table>
            </CardContent>
          </Card>
        </div>

        {/* Sidebar */}
        <div className="space-y-6">
          {/* Workflow Status - Client Component for Polling */}
          <OrderDetailClient orderId={order.id} workflowId={order.workflowId} initialStatus={order.status} />

          {/* Customer Info */}
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-base">
                <User className="h-4 w-4" />
                Customer
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-2">
              <div>
                <div className="text-sm text-muted-foreground">Name</div>
                <div>{order.customerName || "—"}</div>
              </div>
              <div>
                <div className="text-sm text-muted-foreground">Email</div>
                <div>{order.customerEmail || "—"}</div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-base">
                <MapPin className="h-4 w-4" />
                Shipping Address
              </CardTitle>
            </CardHeader>
            <CardContent>
              <ShippingAddress order={order} />
            </CardContent>
          </Card>
        </div>
      </div>
    </MainLayout>
  );
}

/**
 * One row of the order lines table. The SKU links to its item page when `itemId` is known. Price and total show a dash when
 * the line has no unit price.
 */
function OrderLineRow({ line, itemId }: { line: OrderLine; itemId?: number }) {
  let unitPriceText = "—";
  let lineTotalText = "—";

  if (line.unitPrice) {
    unitPriceText = formatDollars(line.unitPrice);
    lineTotalText = formatDollars(line.unitPrice * line.quantity);
  }

  return (
    <TableRow>
      <TableCell className="font-mono">
        {itemId ? (
          <Link href={`/items/${itemId}`} className="inline-flex items-center gap-1 text-primary hover:underline">
            {line.sku}
            <ExternalLink className="h-3 w-3" />
          </Link>
        ) : (
          line.sku
        )}
      </TableCell>
      <TableCell className="text-right font-mono">{line.quantity}</TableCell>
      <TableCell className="text-right font-mono">{unitPriceText}</TableCell>
      <TableCell className="text-right font-mono">{lineTotalText}</TableCell>
    </TableRow>
  );
}

/** The order's shipping address, one line per filled-in part, or a muted note when no address was given. */
function ShippingAddress({ order }: { order: Order }) {
  const hasCityLine = order.shippingCity || order.shippingState || order.shippingPostalCode;
  const hasAddress = order.shippingAddressLine1 || hasCityLine;

  if (!hasAddress) {
    return <p className="text-sm text-muted-foreground">No address provided</p>;
  }

  return (
    <address className="not-italic text-sm leading-relaxed">
      {order.shippingAddressLine1 && <div>{order.shippingAddressLine1}</div>}
      {order.shippingAddressLine2 && <div>{order.shippingAddressLine2}</div>}
      {hasCityLine && (
        <div>
          {order.shippingCity}
          {order.shippingCity && order.shippingState && ", "}
          {order.shippingState} {order.shippingPostalCode}
        </div>
      )}
      {order.shippingCountry && <div>{order.shippingCountry}</div>}
    </address>
  );
}
