import { Bar, BarChart, LabelList, ResponsiveContainer, Tooltip, XAxis } from 'recharts'
import type { Summary } from '../lib/api.ts'
import { money, monthLabel, shortMoney } from '../lib/format.ts'

interface Props {
  trend: Summary['trend']
  selected: string
  onSelect: (month: string) => void
}

/** Six months of spending. Every bar carries its value, so no axis or legend is needed. */
export default function TrendChart({ trend, selected, onSelect }: Props) {
  const bars = trend.map((m) => ({ ...m, fill: m.month === selected ? '#2dd4bf' : 'rgb(255 255 255 / 0.22)' }))
  return (
    <figure className="trend card">
      <figcaption>Last six months</figcaption>
      <div role="img" aria-label={trend.map((m) => `${monthLabel(m.month)}: ${money(m.total)}`).join(', ')}>
        <ResponsiveContainer width="100%" height={230}>
          <BarChart data={bars} margin={{ top: 22, right: 0, bottom: 0, left: 0 }} accessibilityLayer={false}>
            <XAxis
              dataKey="month"
              tickFormatter={(m: string) => monthLabel(m, 'short')}
              axisLine={{ stroke: 'rgb(255 255 255 / 0.2)' }}
              tickLine={false}
              tick={{ fill: '#a9b8b5', fontSize: 14 }}
              interval={0}
            />
            <Tooltip
              cursor={{ fill: 'rgb(255 255 255 / 0.08)' }}
              labelFormatter={(m) => monthLabel(String(m))}
              formatter={(value) => [money(Number(value)), 'Spent']}
              contentStyle={{ background: '#101615', border: '1px solid rgb(255 255 255 / 0.15)', borderRadius: 12 }}
              labelStyle={{ color: '#f1f5f4', fontWeight: 600 }}
              itemStyle={{ color: '#a9b8b5' }}
            />
            <Bar
              dataKey="total"
              radius={[8, 8, 0, 0]}
              maxBarSize={64}
              isAnimationActive={false}
              cursor="pointer"
              onClick={(_, index) => onSelect(trend[index].month)}
            >
              <LabelList
                dataKey="total"
                position="top"
                formatter={(value) => (Number(value) > 0 ? shortMoney(Number(value)) : '')}
                fill="#ffffff"
                fontSize={14}
              />
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
    </figure>
  )
}
