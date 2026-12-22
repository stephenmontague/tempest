import { MainLayout } from "@/components/layout";
import { PageHeader } from "@/components/shared";
import { Button } from "@/components/ui/button";
import { Plus } from "lucide-react";
import Link from "next/link";
import { getOmsClient, Order } from "@/services/oms-client";
import { OrdersList } from "./orders-list";

/** The status filter buttons above the list. "All" has no value, which means no filter. */
const STATUS_FILTERS = [
  { label: "All", value: undefined },
  { label: "Created", value: "CREATED" },
  { label: "Awaiting Wave", value: "AWAITING_WAVE" },
  { label: "Reserved", value: "RESERVED" },
  { label: "Picking", value: "PICKING" },
  { label: "Packing", value: "PACKING" },
  { label: "Shipped", value: "SHIPPED" },
];

async function getOrders(status?: string): Promise<Order[]> {
  const client = getOmsClient();

  try {
    if (status) {
      return await client.getOrdersByStatus(status);
    }

    return await client.getOrders();
  } catch (error) {
    console.error("Failed to fetch orders:", error);

    return [];
  }
}

function ordersListHref(status?: string): string {
  if (status) {
    return `/orders?status=${status}`;
  }

  return "/orders";
}

interface OrdersPageProps {
  searchParams: Promise<{ status?: string }>;
}

export default async function OrdersPage({ searchParams }: OrdersPageProps) {
  const params = await searchParams;
  const orders = await getOrders(params.status);

  return (
    <MainLayout>
      <PageHeader title="Orders" description="Manage customer orders and track fulfillment">
        <Button asChild>
          <Link href="/orders/new">
            <Plus className="h-4 w-4 mr-2" />
            New Order
          </Link>
        </Button>
      </PageHeader>

      <div className="flex gap-2 mb-6 flex-wrap">
        {STATUS_FILTERS.map((filter) => (
          <Button key={filter.label} variant={params.status === filter.value ? "default" : "outline"} size="sm" asChild>
            <Link href={ordersListHref(filter.value)}>{filter.label}</Link>
          </Button>
        ))}
      </div>

      <OrdersList orders={orders} statusFilter={params.status} />
    </MainLayout>
  );
}
