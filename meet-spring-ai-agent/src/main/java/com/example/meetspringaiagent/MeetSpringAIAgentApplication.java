package com.example.meetspringaiagent;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.Scanner;

@SpringBootApplication
public class MeetSpringAIAgentApplication {

  public static void main(String[] args) {
    SpringApplication.run(MeetSpringAIAgentApplication.class, args);
  }

  @Bean
  ApplicationRunner go(Agent<String, GameSelections> agent) {
    return args -> {
      System.out.println("How can I help?\n");

      try (Scanner scanner = new Scanner(System.in)) {
        while (true) {
          System.out.print("> ");
          if (!scanner.hasNextLine()) break;
          var input = scanner.nextLine();
          if (input.isBlank()) continue;

          var answers = agent
              .result(input, RunIdentification.forSession("DEMO"))
              .output();

          for (GameSelection selection : answers.selections()) {
            System.out.println("\n - " + selection.title());
            System.out.println("   Up to " + selection.playerCount() + " players");
            System.out.println("   Play time: " + selection.estimatedPlayTimeMinutes() + " minutes");
            System.out.println("   Reason: " + selection.reason());
          }
        }
      }
    };
  }

}
