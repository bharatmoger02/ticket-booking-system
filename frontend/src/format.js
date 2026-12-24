export const when = iso => new Date(iso).toLocaleString('en-IN',
  { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' })

export const STATUS = {
  PENDING: 'Waiting for payment',
  CONFIRMED: 'Confirmed',
  EXPIRED: 'Expired',
  CANCELLED: 'Cancelled',
}

/** The server marks a hold EXPIRED up to 30 seconds late, so check the time too. */
export const statusOf = (booking, now) =>
  booking.status === 'PENDING' && new Date(booking.expiresAt) <= now ? 'EXPIRED' : booking.status