package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.ApiException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ProblemTest {
    @Test fun causeConnue() {
        assertEquals(Problem.KeyRefused, ApiException(Problem.KeyRefused, 401).problem(Problem.BoardFailed))
        assertEquals(Problem.StationNotFound("Sète"), ProblemException(Problem.StationNotFound("Sète")).problem(Problem.BoardFailed))
    }

    @Test fun messageTechniqueGardeTelQuel() =
        assertEquals(Problem.Raw("Connection reset"), IOException("Connection reset").problem(Problem.BoardFailed))

    @Test fun erreurSansMessage() = assertEquals(Problem.BoardFailed, IOException().problem(Problem.BoardFailed))
}
