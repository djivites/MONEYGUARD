/**
 * A rupee coin drawn with CSS only, so the dashboard does not need the 3D library. It flips each
 * time `value` changes.
 */
export default function FlipCoin({ value }: { value: number }) {
  return (
    <span className="flip-coin" aria-hidden="true">
      <span key={value} className="flip-coin-body">
        {Array.from({ length: 9 }, (_, i) => (
          <i key={i} style={{ transform: `translateZ(${i - 4}px)` }} />
        ))}
        <b>₹</b>
        <b>₹</b>
      </span>
    </span>
  )
}
