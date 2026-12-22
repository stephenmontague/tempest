"use client";

import { MainLayout } from "@/components/layout";
import { PageHeader, ItemCombobox } from "@/components/shared";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Separator } from "@/components/ui/separator";
import { Plus, Trash2, ArrowLeft, Loader2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import { createOrder, NewOrderRequest } from "@/app/actions/orders";
import { toast } from "sonner";

/** Every order goes to this facility for now; there is no facility picker in the MVP. */
const DEFAULT_FACILITY_ID = 1;

/** One editable line in the form. `id` is a client-side key only; it is never sent to the server. */
interface OrderLine {
  id: string;
  sku: string;
  itemId?: number;
  quantity: number;
  unitPrice?: number;
}

function newBlankOrderLine(): OrderLine {
  return { id: crypto.randomUUID(), sku: "", quantity: 1 };
}

/** Trims a text field and turns an empty result into `undefined`, so blank optional fields are left out of the request. */
function optionalText(value: string): string | undefined {
  return value.trim() || undefined;
}

/** Reads the quantity input. An empty or non-numeric value, or 0, falls back to 1. */
function parseQuantity(inputValue: string): number {
  return parseInt(inputValue) || 1;
}

/** Reads the unit price input. An empty input counts as 0. */
function parseUnitPrice(inputValue: string): number {
  if (!inputValue) {
    return 0;
  }

  return parseFloat(inputValue);
}

export default function NewOrderPage() {
  const router = useRouter();
  const [isPending, startTransition] = useTransition();

  const [externalOrderId, setExternalOrderId] = useState("");
  const [customerName, setCustomerName] = useState("");
  const [customerEmail, setCustomerEmail] = useState("");
  const [shippingAddressLine1, setShippingAddressLine1] = useState("");
  const [shippingAddressLine2, setShippingAddressLine2] = useState("");
  const [shippingCity, setShippingCity] = useState("");
  const [shippingState, setShippingState] = useState("");
  const [shippingPostalCode, setShippingPostalCode] = useState("");
  const [shippingCountry, setShippingCountry] = useState("US");

  const [orderLines, setOrderLines] = useState<OrderLine[]>([newBlankOrderLine()]);

  const canRemoveLines = orderLines.length > 1;

  const addOrderLine = () => {
    setOrderLines([...orderLines, newBlankOrderLine()]);
  };

  const removeOrderLine = (id: string) => {
    if (canRemoveLines) {
      setOrderLines(orderLines.filter((line) => line.id !== id));
    }
  };

  /** Applies `changes` to the line with the given id and leaves every other line as it is. */
  const updateOrderLine = (id: string, changes: Partial<OrderLine>) => {
    const updatedLines = orderLines.map((line) => {
      if (line.id !== id) {
        return line;
      }

      return { ...line, ...changes };
    });

    setOrderLines(updatedLines);
  };

  const buildOrderRequest = (): NewOrderRequest => {
    const lines = orderLines.map((line) => ({
      sku: line.sku.trim(),
      quantity: line.quantity,
      unitPrice: line.unitPrice,
    }));

    return {
      externalOrderId: externalOrderId.trim(),
      facilityId: DEFAULT_FACILITY_ID,
      customerName: optionalText(customerName),
      customerEmail: optionalText(customerEmail),
      shippingAddressLine1: optionalText(shippingAddressLine1),
      shippingAddressLine2: optionalText(shippingAddressLine2),
      shippingCity: optionalText(shippingCity),
      shippingState: optionalText(shippingState),
      shippingPostalCode: optionalText(shippingPostalCode),
      shippingCountry: optionalText(shippingCountry),
      lines,
    };
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();

    if (!externalOrderId.trim()) {
      toast.error("External Order ID is required");
      return;
    }

    const hasLineWithoutSku = orderLines.some((line) => !line.sku.trim());

    if (hasLineWithoutSku) {
      toast.error("All order lines must have a SKU");
      return;
    }

    const request = buildOrderRequest();

    startTransition(async () => {
      const result = await createOrder(request);

      if (result.success && result.data) {
        toast.success("Order created successfully", {
          description: `Order #${result.data.orderId} - ${result.data.externalOrderId}`,
        });

        router.push(`/orders/${result.data.orderId}`);
      } else {
        toast.error("Failed to create order", {
          description: result.error,
        });
      }
    });
  };

  return (
    <MainLayout>
      <PageHeader title="Create New Order" description="Submit a new order for fulfillment">
        <Button variant="outline" asChild>
          <Link href="/orders">
            <ArrowLeft className="h-4 w-4 mr-2" />
            Back to Orders
          </Link>
        </Button>
      </PageHeader>

      <form onSubmit={handleSubmit}>
        <div className="grid gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader>
              <CardTitle>Order Details</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <Label htmlFor="externalOrderId">External Order ID *</Label>
                <Input
                  id="externalOrderId"
                  value={externalOrderId}
                  onChange={(event) => setExternalOrderId(event.target.value)}
                  placeholder="e.g., ORD-2024-001"
                  required
                />
                <p className="text-xs text-muted-foreground">Your system&apos;s order identifier</p>
              </div>

              <Separator />

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="customerName">Customer Name</Label>
                  <Input
                    id="customerName"
                    value={customerName}
                    onChange={(event) => setCustomerName(event.target.value)}
                    placeholder="John Doe"
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="customerEmail">Customer Email</Label>
                  <Input
                    id="customerEmail"
                    type="email"
                    value={customerEmail}
                    onChange={(event) => setCustomerEmail(event.target.value)}
                    placeholder="john@example.com"
                  />
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Shipping Address</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <Label htmlFor="addressLine1">Address Line 1</Label>
                <Input
                  id="addressLine1"
                  value={shippingAddressLine1}
                  onChange={(event) => setShippingAddressLine1(event.target.value)}
                  placeholder="123 Main St"
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="addressLine2">Address Line 2</Label>
                <Input
                  id="addressLine2"
                  value={shippingAddressLine2}
                  onChange={(event) => setShippingAddressLine2(event.target.value)}
                  placeholder="Apt 4B"
                />
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="city">City</Label>
                  <Input id="city" value={shippingCity} onChange={(event) => setShippingCity(event.target.value)} placeholder="New York" />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="state">State</Label>
                  <Input id="state" value={shippingState} onChange={(event) => setShippingState(event.target.value)} placeholder="NY" />
                </div>
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <Label htmlFor="postalCode">Postal Code</Label>
                  <Input
                    id="postalCode"
                    value={shippingPostalCode}
                    onChange={(event) => setShippingPostalCode(event.target.value)}
                    placeholder="10001"
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="country">Country</Label>
                  <Input
                    id="country"
                    value={shippingCountry}
                    onChange={(event) => setShippingCountry(event.target.value)}
                    placeholder="US"
                  />
                </div>
              </div>
            </CardContent>
          </Card>
        </div>

        <Card className="mt-6">
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>Order Lines</CardTitle>
            <Button type="button" variant="outline" size="sm" onClick={addOrderLine}>
              <Plus className="h-4 w-4 mr-2" />
              Add Line
            </Button>
          </CardHeader>
          <CardContent>
            <div className="space-y-4">
              {orderLines.map((line) => (
                <OrderLineRow
                  key={line.id}
                  line={line}
                  canRemove={canRemoveLines}
                  onChange={(changes) => updateOrderLine(line.id, changes)}
                  onRemove={() => removeOrderLine(line.id)}
                />
              ))}
            </div>
          </CardContent>
        </Card>

        <div className="flex justify-end gap-4 mt-6">
          <Button type="button" variant="outline" asChild>
            <Link href="/orders">Cancel</Link>
          </Button>
          <Button type="submit" disabled={isPending}>
            {isPending && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
            Create Order
          </Button>
        </div>
      </form>
    </MainLayout>
  );
}

interface OrderLineRowProps {
  line: OrderLine;
  canRemove: boolean;
  onChange: (changes: Partial<OrderLine>) => void;
  onRemove: () => void;
}

/** The item picker, quantity, unit price and delete button for one order line. */
function OrderLineRow({ line, canRemove, onChange, onRemove }: OrderLineRowProps) {
  return (
    <div className="grid grid-cols-[1fr_auto_auto_auto] gap-4 items-end p-4 rounded-lg bg-muted/50">
      <div className="min-w-0 space-y-2">
        <Label>Item *</Label>
        <ItemCombobox value={line.sku} onChange={(sku, itemId) => onChange({ sku, itemId })} placeholder="Select an item..." />
      </div>
      <div className="w-28 space-y-2">
        <Label>Quantity *</Label>
        <Input
          type="number"
          min="1"
          value={line.quantity}
          onChange={(event) => onChange({ quantity: parseQuantity(event.target.value) })}
          required
        />
      </div>
      <div className="w-28 space-y-2">
        <Label>Unit Price</Label>
        <Input
          type="number"
          step="0.01"
          min="0"
          value={line.unitPrice ?? ""}
          onChange={(event) => onChange({ unitPrice: parseUnitPrice(event.target.value) })}
          placeholder="0.00"
        />
      </div>
      <Button type="button" variant="ghost" size="icon" onClick={onRemove} disabled={!canRemove} className="shrink-0">
        <Trash2 className="h-4 w-4 text-destructive" />
      </Button>
    </div>
  );
}
