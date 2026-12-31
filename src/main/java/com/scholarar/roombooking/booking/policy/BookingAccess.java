package com.scholarar.roombooking.booking.policy;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingStatus;
import com.scholarar.roombooking.booking.dto.UpdateBookingRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;

// Who may edit or cancel a booking (A5, A19, A25, A48, A49). Order: who -> still active -> started -> reason.
@Component
public class BookingAccess {

    private final BookingProperties properties;
    private final Clock clock;

    public BookingAccess(BookingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void checkCanEdit(Booking booking, User actor, UpdateBookingRequest change) {
        checkOwnerOrAdmin(booking, actor);
        checkActive(booking);
        if (hasStarted(booking)) {
            if (!isAdmin(actor)) {
                throw alreadyStarted();
            }
            checkOnlyShortened(booking, change);
        }
    }

    public void checkCanCancel(Booking booking, User actor, String reason) {
        checkOwnerOrAdmin(booking, actor);
        checkActive(booking);
        // Owners may undo a booking in its first step; admins may always free the room (A19)
        OffsetDateTime firstStepEnd = booking.getStartAt().plusMinutes(properties.slotMinutes());
        if (!now().isBefore(firstStepEnd) && !isAdmin(actor)) {
            throw alreadyStarted();
        }
        if (!isOwner(booking, actor) && (reason == null || reason.isBlank())) {
            throw new ApiException(ErrorCode.CANCEL_REASON_REQUIRED,
                    "Give a reason when you cancel someone else's booking.");
        }
    }

    // "Before the start" means a booking starting exactly now counts as started
    public boolean hasStarted(Booking booking) {
        return !now().isBefore(booking.getStartAt());
    }

    private void checkOwnerOrAdmin(Booking booking, User actor) {
        if (!isOwner(booking, actor) && !isAdmin(actor)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "You can only change your own bookings.");
        }
    }

    // Finished is worked out from the end time, not stored
    private void checkActive(Booking booking) {
        boolean activeStatus = booking.getStatus() == BookingStatus.APPROVED
                || booking.getStatus() == BookingStatus.PENDING;
        if (!activeStatus) {
            throw new ApiException(ErrorCode.BOOKING_NOT_ACTIVE,
                    "This booking is " + booking.getStatus().name().toLowerCase() + " and can't be changed.");
        }
        if (!now().isBefore(booking.getEndAt())) {
            throw new ApiException(ErrorCode.BOOKING_NOT_ACTIVE, "This booking has already finished.");
        }
    }

    // A48: on a started booking, an admin may only move the end earlier, not before now
    private void checkOnlyShortened(Booking booking, UpdateBookingRequest change) {
        boolean sameDetails = booking.getRoom().getId().equals(change.roomId())
                && booking.getStartAt().isEqual(change.startAt())
                && booking.getAttendees() == change.attendees()
                && booking.getPurpose().equals(change.purpose().strip())
                && Objects.equals(booking.getBookedFor(), blankToNull(change.bookedFor()));
        OffsetDateTime newEnd = change.endAt();
        if (!sameDetails || newEnd.isAfter(booking.getEndAt()) || newEnd.isBefore(now())) {
            throw new ApiException(ErrorCode.BOOKING_ALREADY_STARTED,
                    "This booking has started: you can only move its end earlier, to now or later.");
        }
        if (!newEnd.isAfter(booking.getStartAt())) {
            throw new ApiException(ErrorCode.INVALID_TIME_RANGE, "End time must be after start time.");
        }
        if (!BookingPolicy.isOnSlot(newEnd.atZoneSameInstant(properties.zone()), properties.slotMinutes())) {
            throw new ApiException(ErrorCode.INVALID_TIME_STEP,
                    "The end must be on a " + properties.slotMinutes() + "-minute step, e.g. 09:00 or 09:15.");
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static boolean isOwner(Booking booking, User actor) {
        return booking.getBookedBy().getId().equals(actor.getId());
    }

    private static boolean isAdmin(User actor) {
        return actor.getRole() == Role.ADMIN;
    }

    private static ApiException alreadyStarted() {
        return new ApiException(ErrorCode.BOOKING_ALREADY_STARTED,
                "This booking has already started, so only an admin can change it.");
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
