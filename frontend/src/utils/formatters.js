export function formatCurrency(amount) {
  if (amount == null) return '$0.00'
  const num = typeof amount === 'number' ? amount : parseFloat(amount)
  if (isNaN(num)) return '$0.00'
  return `$${num.toFixed(2)}`
}

export function formatDateTime(dateStr) {
  if (!dateStr) return '-'
  const d = new Date(dateStr)
  if (isNaN(d.getTime())) return dateStr
  return d.toLocaleString()
}

