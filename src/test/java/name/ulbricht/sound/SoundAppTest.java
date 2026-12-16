package name.ulbricht.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/// Checks the start without opening a window or an audio output.
class SoundAppTest {

    @Test
    void aMissingAudioOutputIsReportedInsteadOfShowingTheWindow() {
        final var errors = new ArrayList<String>();
        SoundApp.createAndShow(() -> {
            throw new IllegalStateException("Audio output is not available");
        }, _ -> fail("The window is shown"), errors::add);

        assertEquals(List.of("Audio output is not available"), errors);
    }
}
