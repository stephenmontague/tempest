"use client";

import { useState, useTransition, useEffect } from "react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Truck, Printer, CheckCircle2, DollarSign, Loader2, Package, ExternalLink } from "lucide-react";
import { getShipmentStates, signalPrintLabel, signalShipmentConfirmed, ShipmentState } from "@/app/actions/waves";
import { toast } from "sonner";

/** Workflow steps during which shipments exist and the card is shown. */
const SHIPPING_PHASE_STEPS = ["WAITING_FOR_SHIPMENTS", "CREATING_SHIPMENTS", "AUTO_SHIPPING", "MARKING_SHIPPED", "COMPLETED"];

const SHIPMENTS_POLL_INTERVAL_MS = 2000;

/** Carrier placeholder on a shipment that still needs rate shopping (STANDARD fulfillment mode). */
const PENDING_CARRIER = "PENDING";

// Keys for `loadingAction`, so only the button that was clicked shows a spinner.
function printActionKey(shipmentId: number): string {
  return `print-${shipmentId}`;
}

function confirmActionKey(shipmentId: number): string {
  return `confirm-${shipmentId}`;
}

interface ShipmentsCardProps {
  waveId: number;
  currentStep?: string;
  onOpenRateModal: (shipmentId: number) => void;
}

export function ShipmentsCard({ waveId, currentStep, onOpenRateModal }: ShipmentsCardProps) {
  const router = useRouter();
  const [isPending, startTransition] = useTransition();
  const [shipments, setShipments] = useState<Record<number, ShipmentState>>({});
  const [loadingAction, setLoadingAction] = useState<string | null>(null);

  const showShipments = currentStep !== undefined && SHIPPING_PHASE_STEPS.includes(currentStep);

  useEffect(() => {
    if (!showShipments) {
      return;
    }

    const fetchShipments = async () => {
      const result = await getShipmentStates(waveId);

      if (result.success && result.data) {
        setShipments(result.data);
      }
    };

    fetchShipments();

    const interval = setInterval(fetchShipments, SHIPMENTS_POLL_INTERVAL_MS);

    return () => clearInterval(interval);
  }, [waveId, showShipments]);

  const handlePrintLabel = (shipmentId: number) => {
    setLoadingAction(printActionKey(shipmentId));

    startTransition(async () => {
      const result = await signalPrintLabel(waveId, shipmentId);

      if (result.success) {
        toast.success("Label generated", {
          description: "The shipping label has been generated",
        });

        router.refresh();
      } else {
        toast.error("Failed to print label", {
          description: result.error,
        });
      }

      setLoadingAction(null);
    });
  };

  const handleConfirmShipped = (shipmentId: number) => {
    setLoadingAction(confirmActionKey(shipmentId));

    startTransition(async () => {
      const result = await signalShipmentConfirmed(waveId, shipmentId);

      if (result.success) {
        toast.success("Shipment confirmed", {
          description: "The shipment has been marked as shipped",
        });

        router.refresh();
      } else {
        toast.error("Failed to confirm shipment", {
          description: result.error,
        });
      }

      setLoadingAction(null);
    });
  };

  if (!showShipments) {
    return null;
  }

  const shipmentList = Object.values(shipments);

  if (shipmentList.length === 0) {
    return (
      <Card>
        <CardHeader>
          <CardTitle className="text-base flex items-center gap-2">
            <Truck className="h-5 w-5" />
            Shipments
          </CardTitle>
        </CardHeader>
        <CardContent>
          <p className="text-sm text-muted-foreground text-center py-4">Creating shipments...</p>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-base flex items-center gap-2">
          <Truck className="h-5 w-5" />
          Shipments ({shipmentList.length})
        </CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        {shipmentList.map((shipment) => (
          <ShipmentItem
            key={shipment.shipmentId}
            shipment={shipment}
            isPending={isPending}
            loadingAction={loadingAction}
            onGetRates={() => onOpenRateModal(shipment.shipmentId)}
            onPrintLabel={() => handlePrintLabel(shipment.shipmentId)}
            onConfirmShipped={() => handleConfirmShipped(shipment.shipmentId)}
          />
        ))}
      </CardContent>
    </Card>
  );
}

interface ShipmentItemProps {
  shipment: ShipmentState;
  isPending: boolean;
  loadingAction: string | null;
  onGetRates: () => void;
  onPrintLabel: () => void;
  onConfirmShipped: () => void;
}

/** One shipment with the next human step for its status: get rates, print the label, or confirm it shipped. */
function ShipmentItem({ shipment, isPending, loadingAction, onGetRates, onPrintLabel, onConfirmShipped }: ShipmentItemProps) {
  const awaitingLabel = shipment.status === "CREATED" || shipment.status === "RATE_SELECTED";

  const hasCarrier = Boolean(shipment.carrier) && shipment.carrier !== PENDING_CARRIER;

  // Only STANDARD-mode shipments start without a carrier; they need a rate chosen before a label makes sense.
  const canGetRates = awaitingLabel && shipment.carrier === PENDING_CARRIER;

  const canConfirmShipped = shipment.status === "LABEL_GENERATED";

  const isShipped = shipment.status === "SHIPPED";

  const isPrinting = loadingAction === printActionKey(shipment.shipmentId);

  const isConfirming = loadingAction === confirmActionKey(shipment.shipmentId);

  return (
    <div className="border rounded-lg p-4 space-y-3">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Package className="h-4 w-4 text-muted-foreground" />
          <span className="font-mono text-sm">Order #{shipment.orderId}</span>
        </div>
        <ShipmentStatusBadge status={shipment.status} />
      </div>

      {hasCarrier && (
        <div className="text-sm text-muted-foreground">
          {shipment.carrier} - {shipment.serviceLevel}
        </div>
      )}

      {shipment.trackingNumber && (
        <div className="flex items-center gap-2 text-sm">
          <span className="text-muted-foreground">Tracking:</span>
          <span className="font-mono">{shipment.trackingNumber}</span>
          {shipment.labelUrl && (
            <a href={shipment.labelUrl} target="_blank" rel="noopener noreferrer" className="text-primary hover:underline">
              <ExternalLink className="h-3 w-3" />
            </a>
          )}
        </div>
      )}

      <div className="flex flex-wrap gap-2 pt-2">
        {canGetRates && (
          <Button variant="outline" size="sm" onClick={onGetRates} disabled={isPending}>
            <DollarSign className="h-3 w-3 mr-1" />
            Get Rates
          </Button>
        )}

        {awaitingLabel && (
          <Button variant="default" size="sm" onClick={onPrintLabel} disabled={isPending || isPrinting}>
            {isPrinting ? <Loader2 className="h-3 w-3 mr-1 animate-spin" /> : <Printer className="h-3 w-3 mr-1" />}
            Print Label
          </Button>
        )}

        {canConfirmShipped && (
          <Button
            variant="default"
            size="sm"
            onClick={onConfirmShipped}
            disabled={isPending || isConfirming}
            className="bg-green-600 hover:bg-green-700"
          >
            {isConfirming ? <Loader2 className="h-3 w-3 mr-1 animate-spin" /> : <CheckCircle2 className="h-3 w-3 mr-1" />}
            Confirm Shipped
          </Button>
        )}

        {isShipped && (
          <div className="flex items-center gap-1 text-green-600 text-sm">
            <CheckCircle2 className="h-4 w-4" />
            Shipped
          </div>
        )}
      </div>
    </div>
  );
}

function ShipmentStatusBadge({ status }: { status: string }) {
  switch (status) {
    case "CREATED":
      return <Badge variant="outline">Created</Badge>;
    case "RATE_SELECTED":
      return <Badge variant="secondary">Rate Selected</Badge>;
    case "LABEL_GENERATED":
      return <Badge className="bg-blue-500">Label Ready</Badge>;
    case "SHIPPED":
      return <Badge className="bg-green-500">Shipped</Badge>;
    default:
      return <Badge variant="outline">{status}</Badge>;
  }
}
