package com.example.meetspringaiagent;

public record GameSelection(
    String title,
    int playerCount,
    int estimatedPlayTimeMinutes,
    String reason) {}
