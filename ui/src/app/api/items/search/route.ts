import { getImsClient } from "@/services/ims-client";
import { NextRequest, NextResponse } from "next/server";
import { serviceErrorResponse } from "@/app/api/error-response";

/**
 * GET /api/items/search - Search items by SKU prefix in tempest-api. Backs the item autocomplete.
 */
export async function GET(request: NextRequest) {
  try {
    const searchParams = request.nextUrl.searchParams;
    const query = searchParams.get("q") || "";

    const imsClient = getImsClient();

    const items = await imsClient.searchItems(query);

    return NextResponse.json(items);
  } catch (error) {
    return serviceErrorResponse(error, "Error searching items:", "Failed to search items");
  }
}
