import {
  IconArrowsShuffle,
  IconCarrot,
  IconClock,
  IconGitBranch,
  IconHandStop,
  IconHourglass,
  IconLock,
  IconMinus,
  IconPlayerPlay,
  IconPlus,
  IconToolsKitchen2,
  type TablerIcon,
} from "@/components/icons";
import { IconButton } from "@/components/m3/icon-button";
import type { RecipeListItem, SpanKind } from "@/generated/model";
import type { RowMode } from "@/lib/recipe-graph";
import { formatAmount, formatDuration, formatSpan } from "@/lib/units";
import { cn } from "@/lib/utils";
import { dynamic, type JSX } from "@solidjs/web";
import { omit, Show } from "solid-js";

/** Icon with a visible short label. Icons back up text and never replace it. */
export function IconLabel(props: { icon: TablerIcon; label: string; class?: string }) {
  const Icon = dynamic(() => props.icon);
  return (
    <span class={cn("inline-flex items-center gap-1.5", props.class)}>
      <Icon size={18} stroke-width={1.75} aria-hidden="true" />
      <span>{props.label}</span>
    </span>
  );
}

type RecipeFactsSource = Pick<
  RecipeListItem,
  | "elapsedMinSeconds"
  | "elapsedMaxSeconds"
  | "handsOnMinSeconds"
  | "handsOnMaxSeconds"
  | "visibility"
>;

/** Total time, hands-on time, and "Only you" for a private recipe. */
export function RecipeFacts(props: { recipe: RecipeFactsSource; class?: string }) {
  return (
    <div
      class={cn(
        "flex flex-wrap items-center gap-x-4 gap-y-1 typescale-label-large text-on-surface-variant",
        props.class
      )}
    >
      <IconLabel
        icon={IconClock}
        label={formatSpan(props.recipe.elapsedMinSeconds, props.recipe.elapsedMaxSeconds)}
      />
      <IconLabel
        icon={IconHandStop}
        label={`${formatSpan(props.recipe.handsOnMinSeconds, props.recipe.handsOnMaxSeconds)} hands on`}
      />
      <Show when={props.recipe.visibility === "private"}>
        <IconLabel icon={IconLock} label="Only you" />
      </Show>
    </div>
  );
}

/** A step's number in a filled circle, as the list, the graph, and the editor show it. */
export function StepNumber(props: { value: number | undefined; size?: "sm" | "md" }) {
  return (
    <span
      class={cn(
        "flex shrink-0 items-center justify-center rounded-full bg-primary text-on-primary tabular-nums",
        props.size === "sm" ? "size-7 typescale-label-medium" : "size-8 typescale-label-large"
      )}
      aria-hidden="true"
    >
      {props.value}
    </span>
  );
}

/** "Pick one" for alternatives, "At the same time" for parallel steps. */
export function RowLabel(props: { mode: RowMode; size?: "sm" | "md"; class?: string }) {
  const Icon = dynamic(() => (props.mode === "xor" ? IconArrowsShuffle : IconGitBranch));
  return (
    <span
      class={cn(
        "inline-flex items-center gap-1.5 text-on-surface-variant",
        props.size === "sm" ? "typescale-label-medium" : "typescale-label-large",
        props.class
      )}
    >
      <Icon size={props.size === "sm" ? 14 : 16} aria-hidden="true" />
      {props.mode === "xor" ? "Pick one" : "At the same time"}
    </span>
  );
}

export function Stepper(props: {
  value: number;
  onChange: (value: number) => void;
  max?: number;
  label: string;
}) {
  const min = 1;
  const max = () => props.max ?? 99;
  return (
    <div class="inline-flex items-center gap-1" role="group" aria-label={props.label}>
      <IconButton
        variant="outlined"
        aria-label={`Fewer ${props.label}`}
        disabled={props.value <= min}
        onClick={() => props.onChange(Math.max(min, props.value - 1))}
      >
        <IconMinus aria-hidden="true" />
      </IconButton>
      <output
        class="min-w-12 text-center typescale-title-large text-on-surface tabular-nums"
        aria-live="polite"
      >
        {props.value}
      </output>
      <IconButton
        variant="outlined"
        aria-label={`More ${props.label}`}
        disabled={props.value >= max()}
        onClick={() => props.onChange(Math.min(max(), props.value + 1))}
      >
        <IconPlus aria-hidden="true" />
      </IconButton>
    </div>
  );
}

type ChipProps = JSX.ButtonHTMLAttributes<HTMLButtonElement> & {
  kind: "ingredient" | "tool";
  name: string;
  qty?: number | null;
  unit?: string | null;
  optional?: boolean;
};

/** One item with its amount. Amount is large and tabular, name is short. */
export function ItemChip(props: ChipProps) {
  const rest = omit(props, "kind", "name", "qty", "unit", "optional");
  const amount = () => formatAmount(props.qty, props.unit);
  const Icon = dynamic(() => (props.kind === "ingredient" ? IconCarrot : IconToolsKitchen2));
  return (
    <button
      type="button"
      {...rest}
      class={cn(
        "relative inline-flex min-h-9 cursor-pointer items-center gap-2 rounded-small border border-outline-variant bg-surface-container-low px-3 py-1 typescale-label-large text-on-surface state-layer focus-ring motion-fast",
        props.optional && "border-dashed",
        props.class
      )}
    >
      <Icon size={16} stroke-width={1.75} aria-hidden="true" class="text-primary" />
      <Show when={amount()}>
        <span class="font-semibold tabular-nums">{amount()}</span>
      </Show>
      <span>{props.name}</span>
      <Show when={props.optional}>
        <span class="typescale-label-small text-on-surface-variant">optional</span>
      </Show>
    </button>
  );
}

export const spanIcon: Record<SpanKind, TablerIcon> = {
  active: IconHandStop,
  wait: IconHourglass,
};

export const spanLabel: Record<SpanKind, string> = {
  active: "Hands on",
  wait: "Wait",
};

/** Active and wait differ by icon and border style, not by colour alone. `play` marks a timer start. */
export function SpanBadge(
  props: JSX.ButtonHTMLAttributes<HTMLButtonElement> & {
    kind: SpanKind;
    seconds: number;
    static?: boolean;
    /** Trailing play icon, for a badge that starts a timer. */
    play?: boolean;
  }
) {
  const rest = omit(props, "kind", "seconds", "static", "play");
  const Tag = dynamic(() => (props.static ? "span" : "button"));
  const Icon = dynamic(() => spanIcon[props.kind]);
  return (
    <Tag
      type={props.static ? undefined : "button"}
      {...rest}
      class={cn(
        "relative inline-flex min-h-9 items-center gap-1.5 rounded-small border px-2.5 py-1 typescale-label-large text-on-surface tabular-nums",
        !props.static && "cursor-pointer state-layer focus-ring motion-fast",
        props.kind === "wait"
          ? "border-dashed border-outline"
          : "border-transparent bg-secondary-container text-on-secondary-container",
        props.class
      )}
    >
      <Icon size={16} stroke-width={1.75} aria-hidden="true" />
      <span class="font-semibold">{formatDuration(props.seconds)}</span>
      <span class="typescale-label-small opacity-80">{spanLabel[props.kind]}</span>
      <Show when={props.play}>
        <IconPlayerPlay size={16} stroke-width={1.75} aria-hidden="true" />
      </Show>
    </Tag>
  );
}
