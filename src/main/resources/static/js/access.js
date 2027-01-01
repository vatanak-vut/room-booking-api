// Only hides what would fail; the server decides who may cancel (A5)
export const isAdmin = (me) => me?.role === 'ADMIN';

export function allowedPage(hash, me) {
  if (hash === '#all-bookings' && isAdmin(me)) return hash;
  return hash === '#my-bookings' ? hash : '#';
}

// The owner should know why an admin cancelled (A25)
export const needsReason = (booking, me) => booking.bookedBy.id !== me.id;
