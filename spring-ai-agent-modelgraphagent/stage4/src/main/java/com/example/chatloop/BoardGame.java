package com.example.chatloop;

public record BoardGame(
    String title,
    int minPlayers,
    int maxPlayers,
    int playTime,
    String mechanism) {}
