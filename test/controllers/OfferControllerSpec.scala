package controllers

import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{never, times, verify, when}
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.mockito.MockitoSugar
import play.api.http.Status._
import play.api.libs.json.Json
import play.api.mvc.ControllerComponents
import play.api.test.FakeRequest
import play.api.test.Helpers.{contentAsJson, contentAsString, defaultAwaitTimeout, status, stubControllerComponents}
import services.SearchService
import models.{AllAirlinesUnavailable, Money, Offer, SearchResult}
import org.mockito.Mockito
import org.scalatest.BeforeAndAfterEach

import java.time.Instant
import scala.concurrent.{ExecutionContext, Future}

class OfferControllerSpec extends AnyWordSpec with Matchers with MockitoSugar with BeforeAndAfterEach {

  implicit val ec: ExecutionContext = ExecutionContext.global

  val searchService: SearchService = mock[SearchService]

  val cc: ControllerComponents = stubControllerComponents()

  val incorrectDate = "2025-03-098"

  val origin = "LGW"
  val destination = "HOU"
  val date = "2025-03-03"

  val controller = new OfferController(cc, searchService)

  val offer = Offer("SkyHigh", "SH176", origin, destination, Instant.parse(s"${date}T16:30:00Z"), Instant.parse(s"${date}T17:45:00Z"), Money(BigDecimal("173.79"), "GBP"), Some(6))


  override def beforeEach(): Unit = {
    Mockito.reset(searchService)
  }


  val searchResult: SearchResult =
    SearchResult(List(offer), List("no valid flights for origin, destination and date provided"))


  "OfferController" should {
    "when presented with an incorrect LocalDateTime it should return 400 and not call the service" in {

      val action = controller.get(origin, destination, incorrectDate)
      val result = action(FakeRequest())


      status(result) shouldBe BAD_REQUEST
      contentAsJson(result) shouldBe Json.obj("error" -> s"$incorrectDate is Incorrect format please enter date as 'yyyy-MM-dd' ")
      verify(searchService, never()).offers(any(), any(), any())
    }

    "when presented with valid LocalDateTime we call the service and receive BAD_GATEWAY as airlines are down" in {

      when(searchService.offers(any(), any(), any()))
        .thenReturn(Future.successful(Left(AllAirlinesUnavailable)))

      val action = controller.get(origin, destination, date)
      val result = action(FakeRequest())


      status(result) shouldBe BAD_GATEWAY
      contentAsJson(result) shouldBe Json.obj("error" -> "Both Airlines are unavailable")
      verify(searchService, times(1)).offers(any(), any(), any())
    }

    "when presented with valid LocalDateTime we call the service and receive OK as airlines responded with valid data" in {

      when(searchService.offers(any(), any(), any()))
        .thenReturn(Future.successful(Right(searchResult)))

      val action = controller.get(origin, destination, date)
      val result = action(FakeRequest())


      status(result) shouldBe OK
      contentAsJson(result) shouldBe Json.toJson(searchResult)
      verify(searchService, times(1)).offers(origin, destination, date)
    }

    "when presented with valid LocalDateTime we call the service and receive InternalServerError as an error has occurred on our side" in {

      when(searchService.offers(any(), any(), any()))
        .thenReturn(Future.failed(new RuntimeException("fake internal host name"))) // want this error message not to reach the client but our own custom in the controller

      val action = controller.get(origin, destination, date)
      val result = action(FakeRequest())

      status(result) shouldBe INTERNAL_SERVER_ERROR
      contentAsJson(result) shouldBe Json.obj("error" -> "Something went wrong")
      verify(searchService, times(1)).offers(origin, destination, date)
      contentAsString(result) should not include "fake internal host name"
    }
  }

}
