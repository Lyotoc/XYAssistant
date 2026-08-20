import auction32 from '@/assets/website-icons/32/auction.png'
import cart32 from '@/assets/website-icons/32/cart.png'
import category32 from '@/assets/website-icons/32/category.png'
import customerService32 from '@/assets/website-icons/32/customer-service.png'
import discover32 from '@/assets/website-icons/32/discover.png'
import favorites32 from '@/assets/website-icons/32/favorites.png'
import follow32 from '@/assets/website-icons/32/follow.png'
import home32 from '@/assets/website-icons/32/home.png'
import memberCenter32 from '@/assets/website-icons/32/member-center.png'
import messages32 from '@/assets/website-icons/32/messages.png'
import notifications32 from '@/assets/website-icons/32/notifications.png'
import profile32 from '@/assets/website-icons/32/profile.png'
import publish32 from '@/assets/website-icons/32/publish.png'
import rules32 from '@/assets/website-icons/32/rules.png'
import search32 from '@/assets/website-icons/32/search.png'
import security32 from '@/assets/website-icons/32/security.png'
import settings32 from '@/assets/website-icons/32/settings.png'
import wallet32 from '@/assets/website-icons/32/wallet.png'
import auction64 from '@/assets/website-icons/64/auction.png'
import cart64 from '@/assets/website-icons/64/cart.png'
import category64 from '@/assets/website-icons/64/category.png'
import customerService64 from '@/assets/website-icons/64/customer-service.png'
import discover64 from '@/assets/website-icons/64/discover.png'
import favorites64 from '@/assets/website-icons/64/favorites.png'
import follow64 from '@/assets/website-icons/64/follow.png'
import home64 from '@/assets/website-icons/64/home.png'
import memberCenter64 from '@/assets/website-icons/64/member-center.png'
import messages64 from '@/assets/website-icons/64/messages.png'
import notifications64 from '@/assets/website-icons/64/notifications.png'
import profile64 from '@/assets/website-icons/64/profile.png'
import publish64 from '@/assets/website-icons/64/publish.png'
import rules64 from '@/assets/website-icons/64/rules.png'
import search64 from '@/assets/website-icons/64/search.png'
import security64 from '@/assets/website-icons/64/security.png'
import settings64 from '@/assets/website-icons/64/settings.png'
import wallet64 from '@/assets/website-icons/64/wallet.png'

export const websiteIconNames = [
  'home',
  'category',
  'messages',
  'settings',
  'profile',
  'search',
  'publish',
  'customer-service',
  'notifications',
  'wallet',
  'favorites',
  'auction',
  'cart',
  'discover',
  'follow',
  'member-center',
  'rules',
  'security'
] as const

export type WebsiteIconName = (typeof websiteIconNames)[number]

export const websiteIconAssets: Record<WebsiteIconName, { base: string; retina: string }> = {
  auction: { base: auction32, retina: auction64 },
  cart: { base: cart32, retina: cart64 },
  category: { base: category32, retina: category64 },
  'customer-service': { base: customerService32, retina: customerService64 },
  discover: { base: discover32, retina: discover64 },
  favorites: { base: favorites32, retina: favorites64 },
  follow: { base: follow32, retina: follow64 },
  home: { base: home32, retina: home64 },
  'member-center': { base: memberCenter32, retina: memberCenter64 },
  messages: { base: messages32, retina: messages64 },
  notifications: { base: notifications32, retina: notifications64 },
  profile: { base: profile32, retina: profile64 },
  publish: { base: publish32, retina: publish64 },
  rules: { base: rules32, retina: rules64 },
  search: { base: search32, retina: search64 },
  security: { base: security32, retina: security64 },
  settings: { base: settings32, retina: settings64 },
  wallet: { base: wallet32, retina: wallet64 }
}
