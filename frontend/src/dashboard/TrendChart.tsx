import { Bar, BarChart, LabelList, ResponsiveContainer, Tooltip, XAxis } from 'recharts'
import type { Summary } from '../lib/api.ts'
import { money, monthLabel, shortMoney } from '../lib/format.ts'
import { leanToPointer, motionAllowed } from '../lib/motion.ts'

interface Props {
  trend: Summary['trend']
  selected: string
  onSelect: (month: string) => void
}

/** Six months of spending. Every bar carries its value, so no axis or legend is needed. */
export default function TrendChart({ trend, selected, onSelect }: Props) {
  const bars = trend.map((m) => ({ ...m, fill: m.month === selected ? '#2dd4bf' : 'rgb(255 255 255 / 0.22)' }))
  return (
    <figure className="trend card lit" {...leanToPointer}>
      <figcaption>Last six months</figcaption>
      <div role="img" aria-label={trend.map((m) => `${monthLabel(m.month)}: ${money(m.total)}`).join(', ')}>
        <ResponsiveContainer width="100%" height={230}>
          <BarChart data={bars} margin={{ top: 32, right: 0, bottom: 0, left: 0 }} accessibilityLayer={false}>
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
              shape={Block}
              maxBarSize={64}
              isAnimationActive={motionAllowed()}
              animationDuration={900}
              cursor="pointer"
              onClick={(_, index) => onSelect(trend[index].month)}
            >
              <LabelList
                dataKey="total"
                position="top"
                offset={14}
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

/** A bar with a lid and a side. The front keeps its true height, so the chart stays honest. */
function Block({ x = 0, y = 0, width = 0, height = 0, fill }: { x?: number; y?: number; width?: number; height?: number; fill?: string }) {
  if (height <= 0) return null
  const depth = Math.min(12, width * 0.24)
  const rise = depth * 0.65
  const right = x + width - depth
  return (
    <g fill={fill}>
      <path d={`M${x},${y}h${width - depth}v${height}h${depth - width}z`} />
      <path d={`M${x},${y}l${depth},${-rise}h${width - depth}l${-depth},${rise}z`} style={{ filter: 'brightness(1.35)' }} />
      <path d={`M${right},${y}l${depth},${-rise}v${height}l${-depth},${rise}z`} style={{ filter: 'brightness(0.6)' }} />
    </g>
  )
}
