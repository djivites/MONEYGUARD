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
  const bars = trend.map((m) => ({ ...m, fill: m.month === selected ? '#ffffff' : 'rgb(255 255 255 / 0.45)' }))
  return (
    <figure className="trend">
      <figcaption>Last six months</figcaption>
      <div role="img" aria-label={trend.map((m) => `${monthLabel(m.month)}: ${money(m.total)}`).join(', ')}>
        <ResponsiveContainer width="100%" height={180}>
          <BarChart data={bars} margin={{ top: 22, right: 0, bottom: 0, left: 0 }} accessibilityLayer={false}>
            <XAxis
              dataKey="month"
              tickFormatter={(m: string) => monthLabel(m, 'short')}
              axisLine={{ stroke: 'rgb(255 255 255 / 0.5)' }}
              tickLine={false}
              tick={{ fill: '#ffffff', fontSize: 13 }}
              interval={0}
            />
            <Tooltip
              cursor={{ fill: 'rgb(255 255 255 / 0.08)' }}
              labelFormatter={(m) => monthLabel(String(m))}
              formatter={(value) => [money(Number(value)), 'Spent']}
              contentStyle={{ background: '#ffffff', border: 0, borderRadius: 8 }}
              labelStyle={{ color: '#12211f', fontWeight: 600 }}
              itemStyle={{ color: '#12211f' }}
            />
            <Bar
              dataKey="total"
              radius={[4, 4, 0, 0]}
              maxBarSize={44}
              isAnimationActive={false}
              cursor="pointer"
              onClick={(_, index) => onSelect(trend[index].month)}
            >
              <LabelList
                dataKey="total"
                position="top"
                formatter={(value) => (Number(value) > 0 ? shortMoney(Number(value)) : '')}
                fill="#ffffff"
                fontSize={13}
              />
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
    </figure>
  )
}
