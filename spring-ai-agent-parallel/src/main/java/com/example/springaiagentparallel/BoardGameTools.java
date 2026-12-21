package com.example.springaiagentparallel;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BoardGameTools {

  private final List<BoardGame> games = List.of(
      // Short, lightweight games
      new BoardGame("Can't Stop", 2, 4, 30, "Push your luck"),
      new BoardGame("Just One", 3, 7, 20, "Cooperative word game"),
      new BoardGame("Kingdomino", 2, 4, 25, "Tile placement"),
      new BoardGame("Love Letter", 2, 6, 20, "Deduction"),
      new BoardGame("No Thanks!", 3, 7, 20, "Push your luck"),
      new BoardGame("Skull", 3, 6, 30, "Bluffing"),
      new BoardGame("Splendor", 2, 4, 30, "Engine building"),
      new BoardGame("Sushi Go!", 2, 5, 15, "Card drafting"),
      new BoardGame("The Crew: Mission Deep Sea", 2, 5, 20,
          "Cooperative trick-taking"),
      new BoardGame("The Mind", 2, 4, 20, "Cooperative"),

      // More substantial games
      new BoardGame("Azul", 2, 4, 45, "Tile placement"),
      new BoardGame("Carcassonne", 2, 5, 45, "Tile placement"),
      new BoardGame("Cascadia", 1, 4, 45, "Tile placement"),
      new BoardGame("Dune: Imperium - Uprising", 1, 6, 120,
          "Worker placement and deck building"),
      new BoardGame("Harmonies", 1, 4, 45, "Pattern building"),
      new BoardGame("Heat: Pedal to the Metal", 1, 6, 60,
          "Hand management"),
      new BoardGame("Lords of Waterdeep", 2, 5, 90,
          "Worker placement"),
      new BoardGame("Pandemic", 2, 4, 45, "Cooperative"),
      new BoardGame("Sagrada", 1, 4, 45, "Dice drafting"),
      new BoardGame("Spirit Island", 1, 4, 120, "Cooperative"),
      new BoardGame("Terraforming Mars", 1, 5, 120,
          "Engine building"),
      new BoardGame("The Quest for El Dorado", 2, 4, 60,
          "Deck building"),
      new BoardGame("Ticket to Ride", 2, 5, 60, "Route building"),
      new BoardGame("Wingspan", 1, 5, 70, "Engine building")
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
