"use client";

import { useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { useWorkflowPolling } from "@/hooks/use-polling";
import { WorkflowStatusCard } from "@/components/shared";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Play, CheckCircle2, Package, XCircle, Loader2, AlertTriangle } from "lucide-react";
import {
  releaseWave,
  signalPicksComplete,
  signalPacksComplete,
  cancelWave,
  getWaveWorkflowStatus,
  ReleaseWaveRequest,
  FulfillmentMode,
} from "@/app/actions/waves";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { toast } from "sonner";
import { ShipmentsCard } from "./shipments-card";
import { RateShoppingModal } from "./rate-shopping-modal";

interface Order {
  id: number;
  externalOrderId: string;
  status: string;
  customerName?: string;
}

/** Wave statuses after which the workflow has finished, so there is nothing left to poll or signal. */
const TERMINAL_WAVE_STATUSES = ["COMPLETED", "CANCELLED", "FAILED"];

const STATUS_POLL_INTERVAL_MS = 2000;

const FULFILLMENT_MODE_OPTIONS: { value: FulfillmentMode; id: string; label: string; description: string }[] = [
  {
    value: "STANDARD",
    id: "standard",
    label: "Standard",
    description: "Full HITL with rate shopping, manual label printing, and ship confirmation",
  },
  {
    value: "EXPRESS",
    id: "express",
    label: "Express",
    description: "Skip rate shopping, use default carrier. Manual label and ship confirmation.",
  },
  {
    value: "AUTO_SHIP",
    id: "auto-ship",
    label: "Auto-Ship",
    description: "Fully automated after packing. Labels generated and shipments confirmed automatically.",
  },
];

/**
 * The picks signal is useful while the workflow is creating or waiting on pick tasks. With no step yet (the first poll hasn't
 * returned), the button is shown too so a freshly released wave isn't missing it.
 */
function isPickingStep(currentStep: string | undefined): boolean {
  if (!currentStep) {
    return true;
  }

  return currentStep === "WAITING_FOR_PICKS" || currentStep === "CREATING_PICK_TASKS";
}

/** The packs signal is useful once picking is done: while inventory is consumed or any packing step is running. */
function isPackingStep(currentStep: string | undefined): boolean {
  if (!currentStep) {
    return false;
  }

  return currentStep === "WAITING_FOR_PACKS" || currentStep === "CONSUMING_INVENTORY" || currentStep.includes("PACK");
}

function describeFulfillmentMode(fulfillmentMode: FulfillmentMode): string {
  if (fulfillmentMode === "AUTO_SHIP") {
    return "Auto-ship mode - orders will be shipped automatically";
  }

  if (fulfillmentMode === "EXPRESS") {
    return "Express mode - using default carrier";
  }

  return "Standard mode - full HITL";
}

interface WaveDetailClientProps {
  waveId: number;
  workflowId?: string;
  initialStatus: string;
  canRelease: boolean;
  canSignalPicks: boolean;
  canSignalPacks: boolean;
  canCancel: boolean;
  orders: Order[];
}

export function WaveDetailClient({
  waveId,
  workflowId,
  initialStatus,
  canRelease,
  canSignalPicks,
  canSignalPacks,
  canCancel,
  orders,
}: WaveDetailClientProps) {
  const router = useRouter();
  const [isPending, startTransition] = useTransition();
  const [cancelReason, setCancelReason] = useState("");
  const [showCancelDialog, setShowCancelDialog] = useState(false);
  const [showReleaseDialog, setShowReleaseDialog] = useState(false);
  const [rateModalShipmentId, setRateModalShipmentId] = useState<number | null>(null);

  // Release dialog state
  const [fulfillmentMode, setFulfillmentMode] = useState<FulfillmentMode>("STANDARD");
  const [defaultCarrier, setDefaultCarrier] = useState("USPS");
  const [defaultServiceLevel, setDefaultServiceLevel] = useState("GROUND");

  const isTerminal = TERMINAL_WAVE_STATUSES.includes(initialStatus);

  const { data, isPolling } = useWorkflowPolling(
    async () => {
      const result = await getWaveWorkflowStatus(waveId);

      if (result.success && result.data) {
        return result.data;
      }

      return { status: initialStatus };
    },
    {
      enabled: !!workflowId && !isTerminal,
      intervalMs: STATUS_POLL_INTERVAL_MS,
    },
  );

  const status = data?.status ?? initialStatus;
  const currentStep = data?.currentStep;
  const blockingReason = data?.blockingReason;

  // The server page decides from the DB status whether signals are allowed at all; the live workflow step narrows that down.
  const showPicksButton = canSignalPicks && isPickingStep(currentStep);
  const showPacksButton = canSignalPacks && isPackingStep(currentStep);

  const isStillPolling = isPolling && !TERMINAL_WAVE_STATUSES.includes(status);

  const handleRelease = () => {
    startTransition(async () => {
      // Standard mode rate-shops each shipment, so a default carrier only applies to the other modes.
      const usesDefaultCarrier = fulfillmentMode !== "STANDARD";

      const request: ReleaseWaveRequest = {
        orders: orders.map((order) => ({
          orderId: order.id,
          externalOrderId: order.externalOrderId,
          orderLines: [], // Would need to fetch from backend
          shipTo: undefined,
        })),
        fulfillmentMode,
        defaultCarrier: usesDefaultCarrier ? defaultCarrier : undefined,
        defaultServiceLevel: usesDefaultCarrier ? defaultServiceLevel : undefined,
      };

      const result = await releaseWave(waveId, request);

      if (result.success) {
        toast.success("Wave released successfully", {
          description: describeFulfillmentMode(fulfillmentMode),
        });

        setShowReleaseDialog(false);
        router.refresh();
      } else {
        toast.error("Failed to release wave", {
          description: result.error,
        });
      }
    });
  };

  const handleSignalPicks = () => {
    startTransition(async () => {
      const result = await signalPicksComplete(waveId);

      if (result.success) {
        toast.success("Picks completed signal sent");

        router.refresh();
      } else {
        toast.error("Failed to signal picks complete", {
          description: result.error,
        });
      }
    });
  };

  const handleSignalPacks = () => {
    startTransition(async () => {
      const result = await signalPacksComplete(waveId);

      if (result.success) {
        toast.success("Packs completed signal sent");

        router.refresh();
      } else {
        toast.error("Failed to signal packs complete", {
          description: result.error,
        });
      }
    });
  };

  const handleCancel = () => {
    startTransition(async () => {
      const result = await cancelWave(waveId, cancelReason || "Cancelled by user");

      if (result.success) {
        toast.success("Wave cancelled");

        setShowCancelDialog(false);
        router.refresh();
      } else {
        toast.error("Failed to cancel wave", {
          description: result.error,
        });
      }
    });
  };

  return (
    <>
      <WorkflowStatusCard
        workflowId={workflowId}
        status={status}
        currentStep={currentStep}
        blockingReason={blockingReason}
        isPolling={isStillPolling}
      />

      <Card>
        <CardHeader>
          <CardTitle className="text-base">Actions</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {canRelease && (
            <Dialog open={showReleaseDialog} onOpenChange={setShowReleaseDialog}>
              <DialogTrigger asChild>
                <Button className="w-full justify-start" disabled={isPending}>
                  <Play className="h-4 w-4 mr-2" />
                  Release Wave
                </Button>
              </DialogTrigger>
              <DialogContent className="sm:max-w-md">
                <DialogHeader>
                  <DialogTitle>Release Wave</DialogTitle>
                  <DialogDescription>
                    Choose how this wave should be fulfilled. This affects the level of human interaction required.
                  </DialogDescription>
                </DialogHeader>
                <div className="space-y-4 py-4">
                  <div className="space-y-3">
                    <Label>Fulfillment Mode</Label>
                    <RadioGroup
                      value={fulfillmentMode}
                      onValueChange={(value) => setFulfillmentMode(value as FulfillmentMode)}
                      className="space-y-2"
                    >
                      {FULFILLMENT_MODE_OPTIONS.map((option) => (
                        <FulfillmentModeOption key={option.value} {...option} />
                      ))}
                    </RadioGroup>
                  </div>

                  {fulfillmentMode !== "STANDARD" && (
                    <div className="space-y-3 pt-2 border-t">
                      <div className="space-y-2">
                        <Label htmlFor="carrier">Default Carrier</Label>
                        <Select value={defaultCarrier} onValueChange={setDefaultCarrier}>
                          <SelectTrigger id="carrier">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="USPS">USPS</SelectItem>
                            <SelectItem value="UPS">UPS</SelectItem>
                            <SelectItem value="FEDEX">FedEx</SelectItem>
                          </SelectContent>
                        </Select>
                      </div>
                      <div className="space-y-2">
                        <Label htmlFor="serviceLevel">Service Level</Label>
                        <Select value={defaultServiceLevel} onValueChange={setDefaultServiceLevel}>
                          <SelectTrigger id="serviceLevel">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="GROUND">Ground</SelectItem>
                            <SelectItem value="PRIORITY">Priority</SelectItem>
                            <SelectItem value="EXPRESS">Express</SelectItem>
                          </SelectContent>
                        </Select>
                      </div>
                    </div>
                  )}
                </div>
                <DialogFooter>
                  <Button variant="outline" onClick={() => setShowReleaseDialog(false)}>
                    Cancel
                  </Button>
                  <Button onClick={handleRelease} disabled={isPending}>
                    {isPending && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
                    Release Wave
                  </Button>
                </DialogFooter>
              </DialogContent>
            </Dialog>
          )}

          {showPicksButton && (
            <Button variant="outline" className="w-full justify-start" onClick={handleSignalPicks} disabled={isPending}>
              {isPending ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <CheckCircle2 className="h-4 w-4 mr-2" />}
              Signal Picks Complete
            </Button>
          )}

          {showPacksButton && (
            <Button variant="outline" className="w-full justify-start" onClick={handleSignalPacks} disabled={isPending}>
              {isPending ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <Package className="h-4 w-4 mr-2" />}
              Signal Packs Complete
            </Button>
          )}

          {canCancel && (
            <Dialog open={showCancelDialog} onOpenChange={setShowCancelDialog}>
              <DialogTrigger asChild>
                <Button variant="destructive" className="w-full justify-start" disabled={isPending}>
                  <XCircle className="h-4 w-4 mr-2" />
                  Cancel Wave
                </Button>
              </DialogTrigger>
              <DialogContent>
                <DialogHeader>
                  <DialogTitle className="flex items-center gap-2">
                    <AlertTriangle className="h-5 w-5 text-destructive" />
                    Cancel Wave
                  </DialogTitle>
                  <DialogDescription>
                    This will cancel the wave and release any reserved inventory. This action cannot be undone.
                  </DialogDescription>
                </DialogHeader>
                <div className="space-y-2 py-4">
                  <Label htmlFor="cancelReason">Reason (optional)</Label>
                  <Input
                    id="cancelReason"
                    value={cancelReason}
                    onChange={(e) => setCancelReason(e.target.value)}
                    placeholder="Enter cancellation reason..."
                  />
                </div>
                <DialogFooter>
                  <Button variant="outline" onClick={() => setShowCancelDialog(false)}>
                    Keep Wave
                  </Button>
                  <Button variant="destructive" onClick={handleCancel} disabled={isPending}>
                    {isPending && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
                    Cancel Wave
                  </Button>
                </DialogFooter>
              </DialogContent>
            </Dialog>
          )}

          {isTerminal && (
            <p className="text-sm text-muted-foreground text-center py-2">No actions available for {status.toLowerCase()} waves</p>
          )}
        </CardContent>
      </Card>

      {/* Shipments Card - shown during shipping phase */}
      <ShipmentsCard waveId={waveId} currentStep={currentStep} onOpenRateModal={(shipmentId) => setRateModalShipmentId(shipmentId)} />

      <RateShoppingModal
        waveId={waveId}
        shipmentId={rateModalShipmentId}
        open={rateModalShipmentId !== null}
        onOpenChange={(open) => {
          if (!open) {
            setRateModalShipmentId(null);
          }
        }}
      />
    </>
  );
}

interface FulfillmentModeOptionProps {
  value: FulfillmentMode;
  id: string;
  label: string;
  description: string;
}

function FulfillmentModeOption({ value, id, label, description }: FulfillmentModeOptionProps) {
  return (
    <div className="flex items-start space-x-3">
      <RadioGroupItem value={value} id={id} className="mt-1" />
      <div>
        <Label htmlFor={id} className="font-medium cursor-pointer">
          {label}
        </Label>
        <p className="text-sm text-muted-foreground">{description}</p>
      </div>
    </div>
  );
}
