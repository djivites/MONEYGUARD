package com.moneyguard.ai;

/** Reads receipts and UPI screenshots into text for the extraction agent (Phase 4). */
public interface VisionReader {

	String readImage(byte[] image, String mimeType, String instruction);
}
