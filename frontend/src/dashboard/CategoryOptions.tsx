import type { Category } from '../lib/api.ts'

/** <option>s grouped by top-level category; the group's own name can be chosen too. */
export default function CategoryOptions({ categories }: { categories: Category[] }) {
  return categories
    .filter((top) => top.parentId === null)
    .map((top) => {
      const children = categories.filter((c) => c.parentId === top.id)
      const self = (
        <option key={top.id} value={top.id}>
          {top.name}
        </option>
      )
      if (children.length === 0) return self
      return (
        <optgroup key={top.id} label={top.name}>
          {self}
          {children.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </optgroup>
      )
    })
}
