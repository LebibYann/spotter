/** One destination in a shell's navigation. */
export interface NavItem {
  label: string;
  /** An absolute path. */
  link: string;
  /** The `d` of a 24 px SVG path. Shown in the phone's bottom bar only. */
  icon: string;
  /** Mark the item only on its own path, not on the paths below it. */
  exact?: boolean;
  /** Other paths that belong to this item: a session belongs to Today. */
  also?: readonly string[];
  /** A count to show on the item, with what it counts. Nothing is shown for 0. */
  badge?: { count: number; singular: string; plural: string } | null;
}

/** True when `path` is `prefix` or lies under it. */
export function isUnder(path: string, prefix: string): boolean {
  return path === prefix || path.startsWith(`${prefix}/`);
}

export function isCurrent(item: NavItem, path: string): boolean {
  const own = item.exact ? path === item.link : isUnder(path, item.link);
  return own || (item.also ?? []).some((prefix) => isUnder(path, prefix));
}
