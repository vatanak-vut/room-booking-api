// The room's other bookings that have not ended, in time order (A76)
export function bookedTimes(room, { bookingId, now }) {
  return room.bookings
    .filter((booking) => booking.id !== bookingId && Date.parse(booking.endAt) > now)
    .sort((a, b) => a.startAt.localeCompare(b.startAt));
}
