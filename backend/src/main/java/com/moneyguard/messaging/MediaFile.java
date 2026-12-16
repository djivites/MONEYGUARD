package com.moneyguard.messaging;

/** Downloaded voice note or photo. Kept in memory only and discarded after processing. */
public record MediaFile(byte[] bytes, String mimeType) {
}
