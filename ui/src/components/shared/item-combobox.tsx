"use client";

import { Check, ChevronsUpDown, Loader2 } from "lucide-react";
import * as React from "react";

import { Button } from "@/components/ui/button";
import { Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList } from "@/components/ui/command";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import { cn } from "@/lib/utils";

export interface ItemOption {
  id: number;
  sku: string;
  name: string;
}

interface ItemComboboxProps {
  value: string;
  onChange: (sku: string, itemId?: number) => void;
  placeholder?: string;
  disabled?: boolean;
  className?: string;
}

interface ItemListContentProps {
  loading: boolean;
  items: ItemOption[];
  searchQuery: string;
  selectedSku: string;
  onSelect: (item: ItemOption) => void;
}

/** How long to wait after the last keystroke before searching, so we don't call the API on every character. */
const SEARCH_DEBOUNCE_MS = 300;

/**
 * Asks the API for items matching the query (an empty query returns the default list).
 * Returns null when the API answers with an error status.
 */
async function searchItems(query: string): Promise<ItemOption[] | null> {
  const response = await fetch(`/api/items/search?q=${encodeURIComponent(query)}`);

  if (!response.ok) {
    return null;
  }

  const results: ItemOption[] = await response.json();

  // Keep only the fields the combobox needs.
  return results.map((item) => ({
    id: item.id,
    sku: item.sku,
    name: item.name,
  }));
}

/** The body of the dropdown: a spinner while searching, an empty message when nothing matches, otherwise the list of items. */
function ItemListContent({ loading, items, searchQuery, selectedSku, onSelect }: ItemListContentProps) {
  if (loading) {
    return (
      <div className="flex items-center justify-center py-6">
        <Loader2 className="h-4 w-4 animate-spin" />
        <span className="ml-2 text-sm text-muted-foreground">Searching...</span>
      </div>
    );
  }

  if (items.length === 0) {
    const emptyMessage = searchQuery ? "No items found matching your search." : "No items available.";

    return <CommandEmpty>{emptyMessage}</CommandEmpty>;
  }

  return (
    <CommandGroup>
      {items.map((item) => {
        const checkVisibility = item.sku === selectedSku ? "opacity-100" : "opacity-0";

        return (
          <CommandItem key={item.id} value={item.sku} onSelect={() => onSelect(item)}>
            <Check className={cn("mr-2 h-4 w-4", checkVisibility)} />
            <div className="flex flex-col">
              <span className="font-medium">{item.sku}</span>
              <span className="text-xs text-muted-foreground">{item.name}</span>
            </div>
          </CommandItem>
        );
      })}
    </CommandGroup>
  );
}

/**
 * Combobox component for selecting items by SKU.
 * Pre-loads items on mount and searches backend as user types.
 */
export function ItemCombobox({ value, onChange, placeholder = "Select item...", disabled = false, className }: ItemComboboxProps) {
  const [open, setOpen] = React.useState(false);
  const [items, setItems] = React.useState<ItemOption[]>([]);
  const [loading, setLoading] = React.useState(false);
  const [searchQuery, setSearchQuery] = React.useState("");
  const debounceTimerRef = React.useRef<NodeJS.Timeout | null>(null);

  /** Fetches matching items into state, showing the loading spinner while the request is in flight. */
  const loadItems = React.useCallback(async (query: string, failureMessage: string) => {
    setLoading(true);

    try {
      const matchingItems = await searchItems(query);

      if (matchingItems) {
        setItems(matchingItems);
      }
    } catch (error) {
      console.error(failureMessage, error);
    } finally {
      setLoading(false);
    }
  }, []);

  React.useEffect(() => {
    loadItems("", "Failed to load items:");
  }, [loadItems]);

  // Restart the debounce timer on every keystroke; only the last one actually searches.
  const handleSearch = React.useCallback(
    (query: string) => {
      setSearchQuery(query);

      if (debounceTimerRef.current) {
        clearTimeout(debounceTimerRef.current);
      }

      debounceTimerRef.current = setTimeout(() => {
        loadItems(query, "Failed to search items:");
      }, SEARCH_DEBOUNCE_MS);
    },
    [loadItems],
  );

  // Cancel any pending search when the component unmounts.
  React.useEffect(() => {
    return () => {
      if (debounceTimerRef.current) {
        clearTimeout(debounceTimerRef.current);
      }
    };
  }, []);

  function handleSelect(item: ItemOption) {
    onChange(item.sku, item.id);

    setOpen(false);
    setSearchQuery("");
  }

  const selectedItem = items.find((item) => item.sku === value);

  // Once a SKU is chosen, show "SKU - Name" if we have that item loaded, otherwise just the raw SKU.
  const selectedLabel = selectedItem ? `${selectedItem.sku} - ${selectedItem.name}` : value;

  const triggerLabel = value ? <span className="truncate">{selectedLabel}</span> : placeholder;

  const triggerIcon = loading ? (
    <Loader2 className="ml-2 h-4 w-4 shrink-0 animate-spin opacity-50" />
  ) : (
    <ChevronsUpDown className="ml-2 h-4 w-4 shrink-0 opacity-50" />
  );

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <Button
          variant="outline"
          role="combobox"
          aria-expanded={open}
          disabled={disabled}
          className={cn("w-full justify-between font-normal", !value && "text-muted-foreground", className)}
        >
          {triggerLabel}
          {triggerIcon}
        </Button>
      </PopoverTrigger>
      <PopoverContent className="w-[var(--radix-popover-trigger-width)] p-0" align="start">
        <Command shouldFilter={false}>
          <CommandInput placeholder="Search by SKU..." value={searchQuery} onValueChange={handleSearch} />
          <CommandList>
            <ItemListContent loading={loading} items={items} searchQuery={searchQuery} selectedSku={value} onSelect={handleSelect} />
          </CommandList>
        </Command>
      </PopoverContent>
    </Popover>
  );
}
