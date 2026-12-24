package com.scholarar.roombooking.booking;

import java.time.OffsetDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LAZY: load the room or user only when the code actually uses it
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id")
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booked_by")
    private User bookedBy;

    private String bookedFor;

    private String purpose;

    private int attendees;

    private OffsetDateTime startAt;

    private OffsetDateTime endAt;

    @Enumerated(EnumType.STRING)
    private BookingStatus status;

    private String cancelReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    private OffsetDateTime cancelledAt;

    @Version
    private long version;

    @CreationTimestamp
    @Column(updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    private OffsetDateTime updatedAt;

    protected Booking() {
    }

    public Booking(Room room, User bookedBy, String bookedFor, String purpose, int attendees,
                   OffsetDateTime startAt, OffsetDateTime endAt, BookingStatus status) {
        this.room = room;
        this.bookedBy = bookedBy;
        this.bookedFor = bookedFor;
        this.purpose = purpose;
        this.attendees = attendees;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = status;
    }

    public void update(Room room, String bookedFor, String purpose, int attendees,
                       OffsetDateTime startAt, OffsetDateTime endAt) {
        this.room = room;
        this.bookedFor = bookedFor;
        this.purpose = purpose;
        this.attendees = attendees;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public void cancel(User cancelledBy, String reason, OffsetDateTime cancelledAt) {
        this.status = BookingStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelReason = reason;
        this.cancelledAt = cancelledAt;
    }

    public Long getId() {
        return id;
    }

    public Room getRoom() {
        return room;
    }

    public User getBookedBy() {
        return bookedBy;
    }

    public String getBookedFor() {
        return bookedFor;
    }

    public String getPurpose() {
        return purpose;
    }

    public int getAttendees() {
        return attendees;
    }

    public OffsetDateTime getStartAt() {
        return startAt;
    }

    public OffsetDateTime getEndAt() {
        return endAt;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public User getCancelledBy() {
        return cancelledBy;
    }

    public OffsetDateTime getCancelledAt() {
        return cancelledAt;
    }

    public long getVersion() {
        return version;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
