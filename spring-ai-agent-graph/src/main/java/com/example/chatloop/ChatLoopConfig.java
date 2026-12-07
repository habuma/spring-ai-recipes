package com.example.chatloop;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Scanner;

@Configuration
public class ChatLoopConfig {

  @Bean
  ApplicationRunner go(
      @Qualifier("customerSupportAgent") Agent<String, String> agent) {
    return args -> {
      System.out.println("How can I help?\n");

      try (Scanner scanner = new Scanner(System.in)) {
        while (true) {
          System.out.print("> ");
          if (!scanner.hasNextLine()) break;
          var input = scanner.nextLine();
          if (input.isBlank()) continue;

          var supportResult = agent.result(
              input,
              RunIdentification.forSession("DEMO"));
          var answer = supportResult.output();

          System.out.println("\n - " + answer);
        }
      }
    };
  }

}
