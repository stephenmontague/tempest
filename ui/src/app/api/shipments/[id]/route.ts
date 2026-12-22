import { NextResponse } from "next/server";
import { getSmsClient } from "@/services/sms-client";
import { serviceErrorResponse } from "@/app/api/error-response";

interface RouteParams {
  params: Promise<{ id: string }>;
}

/**
 * GET /api/shipments/[id] - Get a specific shipment from tempest-api.
 */
export async function GET(request: Request, { params }: RouteParams) {
  const { id } = await params;
  const shipmentId = parseInt(id, 10);

  if (isNaN(shipmentId)) {
    return NextResponse.json({ error: "Bad Request", message: "Invalid shipment ID" }, { status: 400 });
  }

  try {
    const smsClient = getSmsClient();

    const shipment = await smsClient.getShipment(shipmentId);

    return NextResponse.json(shipment);
  } catch (error) {
    return serviceErrorResponse(error, "Error fetching shipment:", "Failed to fetch shipment");
  }
}
