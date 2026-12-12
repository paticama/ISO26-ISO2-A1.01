package com.sescam.radiodiagnostics.client.demo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class DemoActorsTest {

    @Test
    void parsesActorsAndDefault() {
        DemoActors actors = new DemoActors(" adm-1 : admissions_staff ,, dr-1:PHYSICIAN", " dr-1 ");

        assertThat(actors.all()).containsExactly(new DemoActors.DemoActor("adm-1", "ADMISSIONS_STAFF"),
                new DemoActors.DemoActor("dr-1", "PHYSICIAN"));
        assertThat(actors.defaultActor()).contains(new DemoActors.DemoActor("dr-1", "PHYSICIAN"));
        assertThat(actors.find(" adm-1")).isPresent();
        assertThat(actors.find("nobody")).isEmpty();
        assertThat(actors.find(null)).isEmpty();
    }

    @Test
    void emptyConfigurationMeansNoActors() {
        assertThat(new DemoActors(null, null).all()).isEmpty();
        assertThat(new DemoActors(" ", " ").defaultActor()).isEmpty();
    }

    @Test
    void rejectsBadEntriesAndUnknownDefault() {
        assertThatIllegalArgumentException().isThrownBy(() -> new DemoActors("adm-1", ""));
        assertThatIllegalArgumentException().isThrownBy(() -> new DemoActors(":PHYSICIAN", ""));
        assertThatIllegalArgumentException().isThrownBy(() -> new DemoActors("dr-1: ", ""));
        assertThatIllegalArgumentException().isThrownBy(() -> new DemoActors("dr-1:PHYSICIAN", "adm-1"))
                .withMessageContaining("adm-1");
    }
}
