import { NextResponse } from "next/server";
import { getImsClient } from "@/services/ims-client";
import { serviceErrorResponse } from "@/app/api/error-response";

/**
 * GET /api/items - Get all items from tempest-api.
 */
export async function GET() {
  try {
    const imsClient = getImsClient();

    const items = await imsClient.getItems();

    return NextResponse.json(items);
  } catch (error) {
    return serviceErrorResponse(error, "Error fetching items:", "Failed to fetch items");
  }
}

/**
 * POST /api/items - Create a new item in tempest-api.
 */
export async function POST(request: Request) {
  try {
    const body = await request.json();

    const imsClient = getImsClient();

    const item = await imsClient.createItem(body);

    return NextResponse.json(item, { status: 201 });
  } catch (error) {
    return serviceErrorResponse(error, "Error creating item:", "Failed to create item");
  }
}
