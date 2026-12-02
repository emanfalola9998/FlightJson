package models

import connectors.{BlueJetConnector, SkyHighConnector}
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.mockito.MockitoSugar.mock

class OffersSpec extends AnyWordSpec with Matchers {

  val mockSkyHighConnector = mock[SkyHighConnector]
  val mockBlueJetConnector = mock[BlueJetConnector]
}
