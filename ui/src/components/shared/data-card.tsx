import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { cn } from "@/lib/utils";
import { LucideIcon } from "lucide-react";

interface Trend {
  value: number;
  label: string;
}

interface DataCardProps {
  title: string;
  value: string | number;
  description?: string;
  icon?: LucideIcon;
  trend?: Trend;
  className?: string;
}

/** Shows a percentage change, e.g. "+12% from last week" in green or "-3% from last week" in red. Zero counts as positive. */
function TrendLine({ trend }: { trend: Trend }) {
  const isPositive = trend.value >= 0;

  const colorClass = isPositive ? "text-success" : "text-destructive";

  // Negative numbers already carry their own "-" sign, so only positive ones need a prefix.
  const sign = isPositive ? "+" : "";

  return (
    <p className={cn("text-xs mt-1", colorClass)}>
      {sign}
      {trend.value}% {trend.label}
    </p>
  );
}

export function DataCard({ title, value, description, icon: Icon, trend, className }: DataCardProps) {
  return (
    <Card className={className}>
      <CardHeader className="flex flex-row items-center justify-between pb-2">
        <CardTitle className="text-sm font-medium text-muted-foreground">{title}</CardTitle>
        {Icon && <Icon className="h-4 w-4 text-muted-foreground" />}
      </CardHeader>
      <CardContent>
        <div className="text-2xl font-bold font-mono">{value}</div>
        {description && <p className="text-xs text-muted-foreground mt-1">{description}</p>}
        {trend && <TrendLine trend={trend} />}
      </CardContent>
    </Card>
  );
}
