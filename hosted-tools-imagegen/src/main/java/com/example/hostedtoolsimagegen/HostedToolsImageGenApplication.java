package com.example.hostedtoolsimagegen;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.part.MediaPart;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.content.Media;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.util.FileCopyUtils;

import java.io.File;
import java.io.IOException;
import java.util.Scanner;

@SpringBootApplication
public class HostedToolsImageGenApplication {

  private static final Logger log = LoggerFactory.getLogger(HostedToolsImageGenApplication.class);

  public static void main(String[] args) {
    SpringApplication.run(HostedToolsImageGenApplication.class, args);
  }

  @Bean
  ApplicationRunner go(ChatClient chatClient) {
    return args -> {
      System.out.println("How can I help?\n");

      try (Scanner scanner = new Scanner(System.in)) {
        while (true) {
          System.out.print("> ");
          if (!scanner.hasNextLine()) break; // to avoid infinite loops in tests
          var input = scanner.nextLine();
          if (input.isBlank()) continue; // allows user to hit return without error
          var chatResponse = chatClient.prompt(input)
              .advisors(SessionAdvisors.session("DEMO"))
              .call()
              .chatResponse();

          var parts = chatResponse.getResult().getOutput().getParts();
          for (var part : parts) {
            String result = handlePart(part);
            if (!result.isBlank()) {
              System.out.println("\n - " + result);
            }
          }
        }
      }
    };
  }

  String handlePart(MessagePart part) {
    return switch (part) {
      case TextPart text when !text.text().isBlank() -> text.text();
      case MediaPart media -> saveImage(media.media());
      default -> "";
    };
  }

  private String saveImage(Media media) {
    try {
      String filename = "generated-image-" + System.currentTimeMillis() + ".png";
      File file = new File(System.getProperty("user.home"), filename);
      var bytes = media.getDataAsByteArray();
      FileCopyUtils.copy(bytes, file);
      return "Wrote image to " + file.getAbsolutePath();
    } catch (IOException e) {
      return "Failed to save image";
    }
  }
}
