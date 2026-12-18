import '@testing-library/jest-dom/vitest'
import { configure } from '@testing-library/react'

// The first test to open the dashboard also waits for the chart library to load.
configure({ asyncUtilTimeout: 5000 })

// jsdom has no modal dialogs yet; opening and closing is all the tests need.
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true
}
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  this.open = false
}
