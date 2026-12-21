package com.example.springaiagentparallel;

public record BoardGame(
    String title,
    int minPlayers,
    int maxPlayers,
    int playTime,
    String mechanism) {}
