package com.example.chatloop;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BoardGameTools {

  private final List<BoardGame> games = List.of(
      new BoardGame("Azul", 2, 4, 45, "Tile placement"),
      new BoardGame("Sagrada", 1, 4, 45, "Dice drafting"),
      new BoardGame("Cascadia", 1, 4, 45, "Tile placement"),
      new BoardGame("Carcassonne", 2, 5, 45, "Tile placement"),
      new BoardGame("Kingdomino", 2, 4, 25, "Tile placement"),
      new BoardGame("Harmonies", 1, 4, 45, "Pattern building"),
      new BoardGame("Splendor", 2, 4, 30, "Engine building")
  );

  @Tool(description = """
      Find board games available in our catalog that
      accommodate the specified number of players
      and maximum playing time.
      """)
  public List<BoardGame> findGames(
      int playerCount, int maxPlayTime) {

    return games.stream()
        .filter(g -> g.minPlayers() <= playerCount)
        .filter(g -> g.maxPlayers() >= playerCount)
        .filter(g -> g.playTime() <= maxPlayTime)
        .toList();
  }
}
