package com.scholarar.roombooking.booking.policy;

import java.time.OffsetDateTime;

public record TimeRange(OffsetDateTime startAt, OffsetDateTime endAt) {
}
