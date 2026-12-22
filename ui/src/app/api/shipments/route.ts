import { NextResponse } from "next/server";
import { getSmsClient } from "@/services/sms-client";
import { serviceErrorResponse } from "@/app/api/error-response";

/**
 * GET /api/shipments - Get all shipments from tempest-api.
 */
export async function GET() {
  try {
    const smsClient = getSmsClient();

    const shipments = await smsClient.getShipments();

    return NextResponse.json(shipments);
  } catch (error) {
    return serviceErrorResponse(error, "Error fetching shipments:", "Failed to fetch shipments");
  }
}

/**
 * POST /api/shipments - Create a new shipment in tempest-api.
 */
export async function POST(request: Request) {
  try {
    const body = await request.json();

    const smsClient = getSmsClient();

    const shipment = await smsClient.createShipment(body);

    return NextResponse.json(shipment, { status: 201 });
  } catch (error) {
    return serviceErrorResponse(error, "Error creating shipment:", "Failed to create shipment");
  }
}
