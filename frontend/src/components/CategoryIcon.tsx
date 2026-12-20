import {
  AirplaneTiltIcon,
  CoinsIcon,
  FilmSlateIcon,
  FirstAidKitIcon,
  ForkKnifeIcon,
  GiftIcon,
  GraduationCapIcon,
  HouseIcon,
  LightningIcon,
  ScissorsIcon,
  ShoppingBagIcon,
  TaxiIcon,
  type Icon,
} from '@phosphor-icons/react'

/** One icon for each top-level category, as named by the backend's CategorySeeder. */
const ICONS: Record<string, Icon> = {
  Food: ForkKnifeIcon,
  Transport: TaxiIcon,
  Shopping: ShoppingBagIcon,
  Bills: LightningIcon,
  Housing: HouseIcon,
  Entertainment: FilmSlateIcon,
  Health: FirstAidKitIcon,
  Education: GraduationCapIcon,
  Travel: AirplaneTiltIcon,
  'Personal care': ScissorsIcon,
  'Gifts and donations': GiftIcon,
}

/** Decoration beside the category's name, so screen readers skip it. Anything else gets coins. */
export default function CategoryIcon({ name, className }: { name?: string | null; className?: string }) {
  const Shape = ICONS[name ?? ''] ?? CoinsIcon
  return <Shape className={className} weight="fill" aria-hidden="true" />
}
