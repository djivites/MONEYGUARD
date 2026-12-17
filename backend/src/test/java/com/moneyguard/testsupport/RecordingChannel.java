package com.moneyguard.testsupport;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;

/** A chat channel for tests: records everything the bot sends instead of sending it. */
public class RecordingChannel implements MessagingChannel {

	public record Sent(String recipientId, String ref, String text, List<List<ReplyButton>> buttons) {

		public List<String> buttonIds() {
			return buttons.stream().flatMap(List::stream).map(ReplyButton::id).toList();
		}

		public List<String> buttonTitles() {
			return buttons.stream().flatMap(List::stream).map(ReplyButton::title).toList();
		}
	}

	public record Edited(String recipientId, String ref, String text, List<List<ReplyButton>> buttons) {
	}

	public final List<Sent> sent = new CopyOnWriteArrayList<>();
	public final List<Edited> edited = new CopyOnWriteArrayList<>();
	public final List<String> acknowledged = new CopyOnWriteArrayList<>();
	private final AtomicLong refs = new AtomicLong(100);

	@Override
	public ChannelType type() {
		return ChannelType.TELEGRAM;
	}

	@Override
	public String send(String recipientId, String text, List<List<ReplyButton>> buttonRows) {
		String ref = String.valueOf(refs.incrementAndGet());
		sent.add(new Sent(recipientId, ref, text, buttonRows == null ? List.of() : buttonRows));
		return ref;
	}

	@Override
	public void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows) {
		edited.add(new Edited(recipientId, messageRef, text, buttonRows == null ? List.of() : buttonRows));
	}

	@Override
	public void acknowledge(String interactionId, String toast) {
		acknowledged.add(interactionId);
	}

	@Override
	public MediaFile downloadMedia(String mediaId) {
		return new MediaFile(new byte[0], "application/octet-stream");
	}

	public Sent last() {
		return sent.getLast();
	}

	public void clear() {
		sent.clear();
		edited.clear();
		acknowledged.clear();
	}
}
