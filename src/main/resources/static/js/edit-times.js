// The room's free times, with the booking's own time counted as free (A70)
export function freeTimesWith(room, bookingId) {
  const own = room.bookings.find(({ id }) => id === bookingId);
  if (!own) return room.freeTimes;

  const before = room.freeTimes.find((free) => free.endAt === own.startAt);
  const after = room.freeTimes.find((free) => free.startAt === own.endAt);
  const joined = { startAt: (before ?? own).startAt, endAt: (after ?? own).endAt };
  return [...room.freeTimes.filter((free) => free !== before && free !== after), joined]
    .sort((a, b) => a.startAt.localeCompare(b.startAt));
}
