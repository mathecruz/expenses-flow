package guru.quarkus.expense.presentation.data;

import java.net.URL;

public record PreSignedURLResponse(URL preSignedURL, String correlationID) {
}
