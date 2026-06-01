package com.gubee.stock.adapter.in.rest.dto;

public record EventAcceptedResponse(String eventId, String status) {

    public static EventAcceptedResponse accepted(String eventId) {
        return new EventAcceptedResponse(eventId, "ACCEPTED");
    }
}
