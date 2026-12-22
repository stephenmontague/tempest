import { NextRequest, NextResponse } from "next/server";
import { getImsClient } from "@/services/ims-client";
import { serviceErrorResponse } from "@/app/api/error-response";

interface RouteParams {
  params: Promise<{ sku: string }>;
}

/**
 * GET /api/items/sku/[sku] - Get an item by SKU from tempest-api.
 */
export async function GET(request: NextRequest, { params }: RouteParams) {
  try {
    const { sku } = await params;

    const imsClient = getImsClient();

    const item = await imsClient.getItemBySku(sku);

    if (!item) {
      return NextResponse.json({ error: "Not Found", message: `Item with SKU '${sku}' not found` }, { status: 404 });
    }

    return NextResponse.json(item);
  } catch (error) {
    return serviceErrorResponse(error, "Error fetching item by SKU:", "Failed to fetch item");
  }
}
