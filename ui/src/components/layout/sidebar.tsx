"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cn } from "@/lib/utils";
import { LayoutDashboard, Package, ShoppingCart, Layers, Truck, Settings, ChevronLeft, ChevronRight, LucideIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { Separator } from "@/components/ui/separator";

interface NavigationItem {
  name: string;
  href: string;
  icon: LucideIcon;
}

const navigation: NavigationItem[] = [
  {
    name: "Dashboard",
    href: "/dashboard",
    icon: LayoutDashboard,
  },
  {
    name: "Orders",
    href: "/orders",
    icon: ShoppingCart,
  },
  {
    name: "Items",
    href: "/items",
    icon: Package,
  },
  {
    name: "Waves",
    href: "/waves",
    icon: Layers,
  },
  {
    name: "Shipments",
    href: "/shipments",
    icon: Truck,
  },
];

const bottomNavigation: NavigationItem[] = [
  {
    name: "Settings",
    href: "/settings",
    icon: Settings,
  },
];

/** The square "T" badge shown in both the expanded and collapsed logo. */
function LogoMark() {
  return (
    <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-sidebar-primary">
      <span className="font-bold text-sidebar-primary-foreground text-sm">T</span>
    </div>
  );
}

/** When collapsed, only the badge is shown (centered); when expanded, the badge sits next to the "Tempest" name. */
function SidebarLogo({ collapsed }: { collapsed: boolean }) {
  if (collapsed) {
    return (
      <Link href="/dashboard" className="mx-auto">
        <LogoMark />
      </Link>
    );
  }

  return (
    <Link href="/dashboard" className="flex items-center gap-2">
      <LogoMark />
      <span className="font-semibold text-sidebar-foreground tracking-tight">Tempest</span>
    </Link>
  );
}

interface SidebarLinkProps {
  item: NavigationItem;
  pathname: string;
  collapsed: boolean;
}

/** One navigation entry. It is highlighted while the current page is at or below its href; the label is hidden when collapsed. */
function SidebarLink({ item, pathname, collapsed }: SidebarLinkProps) {
  const isActive = pathname.startsWith(item.href);

  const activeStateClasses = isActive
    ? "bg-sidebar-accent text-sidebar-accent-foreground"
    : "text-sidebar-foreground/70 hover:bg-sidebar-accent/50 hover:text-sidebar-foreground";

  const Icon = item.icon;

  return (
    <Link
      href={item.href}
      className={cn("flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors", activeStateClasses)}
    >
      <Icon className="h-5 w-5 shrink-0" />
      {!collapsed && <span>{item.name}</span>}
    </Link>
  );
}

/** The collapse button shows a single "expand" arrow when collapsed, and an arrow plus "Collapse" label when expanded. */
function CollapseButtonContent({ collapsed }: { collapsed: boolean }) {
  if (collapsed) {
    return <ChevronRight className="h-4 w-4" />;
  }

  return (
    <>
      <ChevronLeft className="h-4 w-4 mr-2" />
      <span>Collapse</span>
    </>
  );
}

export function Sidebar() {
  const pathname = usePathname();
  const [collapsed, setCollapsed] = useState(false);

  const widthClass = collapsed ? "w-16" : "w-64";

  return (
    <aside className={cn("flex flex-col border-r border-sidebar-border bg-sidebar transition-all duration-300", widthClass)}>
      <div className="flex h-16 items-center justify-between px-4 border-b border-sidebar-border">
        <SidebarLogo collapsed={collapsed} />
      </div>

      <div className="flex-1 py-4 overflow-auto">
        <nav className="space-y-1 px-2">
          {navigation.map((item) => (
            <SidebarLink key={item.name} item={item} pathname={pathname} collapsed={collapsed} />
          ))}
        </nav>
      </div>

      {/* Bottom section */}
      <div className="mt-auto">
        <Separator className="bg-sidebar-border" />
        <nav className="space-y-1 p-2">
          {bottomNavigation.map((item) => (
            <SidebarLink key={item.name} item={item} pathname={pathname} collapsed={collapsed} />
          ))}
        </nav>

        <div className="p-2 border-t border-sidebar-border">
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setCollapsed(!collapsed)}
            className={cn(
              "w-full justify-center text-sidebar-foreground/70 hover:text-sidebar-foreground hover:bg-sidebar-accent/50",
              !collapsed && "justify-start",
            )}
          >
            <CollapseButtonContent collapsed={collapsed} />
          </Button>
        </div>
      </div>
    </aside>
  );
}
