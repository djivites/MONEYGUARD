import { WarningIcon } from '@phosphor-icons/react'
import CategoryIcon from '../components/CategoryIcon.tsx'
import type { Budget } from '../lib/api.ts'
import { money } from '../lib/format.ts'

/** The bot warns at the same share; see BudgetService.WARN_PERCENT. */
const WARN_AT = 0.8

/** One bar per budget. The words say how it stands, so the color is never the only sign. */
export default function Budgets({ budgets }: { budgets: Budget[] }) {
  return (
    <ul className="budgets">
      {budgets.map((b) => {
        const left = Math.round((b.limit - b.spent) * 100) / 100
        const level = left < 0 ? 'over' : b.spent >= b.limit * WARN_AT ? 'near' : 'fine'
        return (
          <li key={b.name} className={`budget-${level}`}>
            <span className="tile">
              <CategoryIcon name={b.name} />
            </span>
            <span className="bar-name">{b.name === 'Total' ? 'Everything' : b.name}</span>
            <span className="budget-left">
              {level !== 'fine' && <WarningIcon weight="fill" aria-hidden="true" />}
              {left < 0 ? `${money(-left)} over` : `${money(left)} left`}
            </span>
            <span className="bar-track">
              <span style={{ width: `${Math.min(100, (b.spent / b.limit) * 100)}%` }} />
            </span>
            <span className="muted budget-sum">
              {money(b.spent)} of {money(b.limit)}
            </span>
          </li>
        )
      })}
    </ul>
  )
}
