package com.moneyguard.users;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(length = 100)
	private String name;

	@ColumnDefault("'en'")
	@Column(nullable = false, length = 10)
	private String language = "en";

	@ColumnDefault("'Asia/Kolkata'")
	@Column(nullable = false, length = 64)
	private String timezone = "Asia/Kolkata";

	private LocalTime quietHoursStart;

	private LocalTime quietHoursEnd;

	/** Whether the bot may send its weekly summary. */
	@ColumnDefault("true")
	@Column(nullable = false)
	private boolean weeklySummary = true;

	/** When the user accepted the data-handling notice on first use. */
	private Instant consentAt;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getLanguage() { return language; }
	public void setLanguage(String language) { this.language = language; }
	public String getTimezone() { return timezone; }
	public void setTimezone(String timezone) { this.timezone = timezone; }
	public LocalTime getQuietHoursStart() { return quietHoursStart; }
	public void setQuietHoursStart(LocalTime quietHoursStart) { this.quietHoursStart = quietHoursStart; }
	public LocalTime getQuietHoursEnd() { return quietHoursEnd; }
	public void setQuietHoursEnd(LocalTime quietHoursEnd) { this.quietHoursEnd = quietHoursEnd; }
	public boolean isWeeklySummary() { return weeklySummary; }
	public void setWeeklySummary(boolean weeklySummary) { this.weeklySummary = weeklySummary; }
	public Instant getConsentAt() { return consentAt; }
	public void setConsentAt(Instant consentAt) { this.consentAt = consentAt; }
	public Instant getCreatedAt() { return createdAt; }
}
