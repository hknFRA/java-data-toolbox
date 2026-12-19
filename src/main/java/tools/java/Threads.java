package tools.java;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// todo
//  explore virtual threads
public class Threads {

    public static void launch() {
        try (ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor()) {
            executorService.submit(() -> {
                System.out.println("hello");
            });
        }
    }


}
