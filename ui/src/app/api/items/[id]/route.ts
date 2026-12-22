import { NextResponse } from "next/server";
import { getImsClient } from "@/services/ims-client";
import { serviceErrorResponse } from "@/app/api/error-response";

interface RouteParams {
  params: Promise<{ id: string }>;
}

/**
 * GET /api/items/[id] - Get a specific item from tempest-api.
 */
export async function GET(request: Request, { params }: RouteParams) {
  const { id } = await params;
  const itemId = parseInt(id, 10);

  if (isNaN(itemId)) {
    return NextResponse.json({ error: "Bad Request", message: "Invalid item ID" }, { status: 400 });
  }

  try {
    const imsClient = getImsClient();

    const item = await imsClient.getItem(itemId);

    return NextResponse.json(item);
  } catch (error) {
    return serviceErrorResponse(error, "Error fetching item:", "Failed to fetch item");
  }
}
