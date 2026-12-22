import { MainLayout } from "@/components/layout";
import { PageHeader, DataCard } from "@/components/shared";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { ShoppingCart, Package, Layers, Truck, Plus, ArrowRight, Activity, Inbox, LucideIcon } from "lucide-react";
import Link from "next/link";
import { getOmsClient } from "@/services/oms-client";
import { getImsClient } from "@/services/ims-client";
import { getWmsClient } from "@/services/wms-client";
import { getSmsClient } from "@/services/sms-client";

// Force dynamic rendering - dashboard data should always be fresh
export const dynamic = "force-dynamic";

/** Order statuses that mean the order is somewhere between reservation and shipping. */
const ORDER_STATUSES_IN_FULFILLMENT = ["RESERVED", "PICKING", "PACKING"];

/** Wave statuses that mean the wave's execution workflow is running. */
const ACTIVE_WAVE_STATUSES = ["RELEASED", "IN_PROGRESS"];

/** The steps shown to a new user before there is any data in the system. */
const GETTING_STARTED_STEPS = [
  { title: "Add items to your catalog", description: "Create SKUs for products you'll be fulfilling" },
  { title: "Create orders", description: "Submit customer orders to be batched into waves" },
  { title: "Create and release waves", description: "Batch orders into waves for fulfillment" },
  { title: "Signal completion", description: "Mark picks and packs complete to progress workflows" },
];

interface DashboardStats {
  orders: { total: number; awaitingWave: number; inProgress: number };
  items: { total: number; active: number };
  waves: { created: number; inProgress: number };
  shipments: { pending: number; inTransit: number };
}

/**
 * Collects the counts shown on the dashboard. Each service is queried on its own so one being down only zeroes its own numbers
 * instead of breaking the whole page.
 */
async function fetchDashboardStats(): Promise<DashboardStats> {
  const stats: DashboardStats = {
    orders: { total: 0, awaitingWave: 0, inProgress: 0 },
    items: { total: 0, active: 0 },
    waves: { created: 0, inProgress: 0 },
    shipments: { pending: 0, inTransit: 0 },
  };

  try {
    const omsClient = getOmsClient();
    const orders = await omsClient.getOrders();

    stats.orders.total = orders.length;
    stats.orders.awaitingWave = orders.filter((order) => order.status === "AWAITING_WAVE").length;
    stats.orders.inProgress = orders.filter((order) => ORDER_STATUSES_IN_FULFILLMENT.includes(order.status)).length;
  } catch {
    // Service unavailable - use defaults
  }

  try {
    const imsClient = getImsClient();
    const items = await imsClient.getItems();

    stats.items.total = items.length;
    stats.items.active = items.filter((item) => item.active).length;
  } catch {
    // Service unavailable - use defaults
  }

  try {
    const wmsClient = getWmsClient();
    const waves = await wmsClient.getWaves();

    stats.waves.created = waves.filter((wave) => wave.status === "CREATED").length;
    stats.waves.inProgress = waves.filter((wave) => ACTIVE_WAVE_STATUSES.includes(wave.status)).length;
  } catch {
    // Service unavailable - use defaults
  }

  try {
    const smsClient = getSmsClient();
    const shipments = await smsClient.getShipments();

    stats.shipments.pending = shipments.filter((shipment) => shipment.status === "PENDING").length;
    stats.shipments.inTransit = shipments.filter((shipment) => shipment.status === "IN_TRANSIT").length;
  } catch {
    // Service unavailable - use defaults
  }

  return stats;
}

export default async function DashboardPage() {
  const stats = await fetchDashboardStats();

  const hasNoData = stats.orders.total === 0 && stats.items.total === 0 && stats.waves.created === 0 && stats.waves.inProgress === 0;

  return (
    <MainLayout>
      <PageHeader title="Dashboard" description="Overview of your warehouse operations">
        <Button asChild>
          <Link href="/orders/new">
            <Plus className="h-4 w-4 mr-2" />
            New Order
          </Link>
        </Button>
      </PageHeader>

      {/* Stats Grid */}
      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4 mb-6">
        <DataCard
          title="Total Orders"
          value={stats.orders.total}
          description={`${stats.orders.awaitingWave} awaiting wave`}
          icon={ShoppingCart}
        />
        <DataCard title="Active Items" value={stats.items.active} description={`${stats.items.total} total in catalog`} icon={Package} />
        <DataCard
          title="Active Waves"
          value={stats.waves.inProgress}
          description={`${stats.waves.created} created, ready to release`}
          icon={Layers}
        />
        <DataCard
          title="Pending Shipments"
          value={stats.shipments.pending}
          description={`${stats.shipments.inTransit} in transit`}
          icon={Truck}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="text-lg">Quick Actions</CardTitle>
          </CardHeader>
          <CardContent className="grid gap-3">
            <QuickActionLink href="/orders/new" icon={ShoppingCart} label="Create New Order" />
            <QuickActionLink href="/waves/new" icon={Layers} label="Create Wave" />
            <QuickActionLink href="/items/new" icon={Package} label="Add New Item" />
            <QuickActionLink href="/orders?status=AWAITING_WAVE" icon={Activity} label="View Orders Awaiting Wave" />
          </CardContent>
        </Card>

        {/* Getting Started / Status */}
        <Card>
          <CardHeader>
            <CardTitle className="text-lg">{hasNoData ? "Getting Started" : "System Status"}</CardTitle>
          </CardHeader>
          <CardContent>{hasNoData ? <GettingStartedSteps /> : <SystemConnectedMessage />}</CardContent>
        </Card>
      </div>

      {/* Workflow Status Overview */}
      <Card className="mt-6">
        <CardHeader>
          <CardTitle className="text-lg flex items-center gap-2">
            <Activity className="h-5 w-5" />
            Active Workflows
          </CardTitle>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-3">
            <WorkflowCountTile
              count={stats.orders.inProgress}
              countClassName="text-primary"
              label="Orders In Fulfillment"
              href="/orders?status=RESERVED"
            />
            <WorkflowCountTile
              count={stats.waves.inProgress}
              countClassName="text-accent"
              label="Wave Execution Workflows"
              href="/waves?status=RELEASED"
            />
            <WorkflowCountTile
              count={stats.shipments.pending}
              countClassName="text-success"
              label="Pending Shipments"
              href="/shipments?status=PENDING"
            />
          </div>
        </CardContent>
      </Card>
    </MainLayout>
  );
}

interface QuickActionLinkProps {
  href: string;
  icon: LucideIcon;
  label: string;
}

/** A full-width outline button with an icon and label on the left and an arrow on the right. */
function QuickActionLink({ href, icon: Icon, label }: QuickActionLinkProps) {
  return (
    <Button variant="outline" className="justify-between" asChild>
      <Link href={href}>
        <span className="flex items-center gap-2">
          <Icon className="h-4 w-4" />
          {label}
        </span>
        <ArrowRight className="h-4 w-4" />
      </Link>
    </Button>
  );
}

/** Numbered onboarding checklist, shown while the system has no orders, items or waves yet. */
function GettingStartedSteps() {
  return (
    <div className="space-y-4">
      {GETTING_STARTED_STEPS.map((step, index) => (
        <div key={step.title} className="flex items-start gap-3 text-sm">
          <div className="mt-0.5 flex h-5 w-5 items-center justify-center rounded-full bg-muted text-xs font-medium">{index + 1}</div>
          <div>
            <p className="font-medium">{step.title}</p>
            <p className="text-muted-foreground">{step.description}</p>
          </div>
        </div>
      ))}
    </div>
  );
}

function SystemConnectedMessage() {
  return (
    <div className="flex flex-col items-center justify-center py-6 text-center">
      <Inbox className="h-10 w-10 text-muted-foreground mb-3" />
      <p className="text-sm text-muted-foreground">Backend services connected. View activity in the respective sections.</p>
    </div>
  );
}

interface WorkflowCountTileProps {
  count: number;
  countClassName: string;
  label: string;
  href: string;
}

/** A big colored count with a label and a "View all" link to the filtered list. */
function WorkflowCountTile({ count, countClassName, label, href }: WorkflowCountTileProps) {
  return (
    <div className="p-4 rounded-lg bg-muted/50 border">
      <div className={`text-2xl font-bold font-mono ${countClassName}`}>{count}</div>
      <div className="text-sm text-muted-foreground mt-1">{label}</div>
      <Button variant="link" className="px-0 h-auto mt-2" asChild>
        <Link href={href}>View all →</Link>
      </Button>
    </div>
  );
}
