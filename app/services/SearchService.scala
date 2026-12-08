package services

import connectors.SkyHighConnector
import connectors.BlueJetConnector
import mappers.SkyHighMapper
import mappers.BlueJetMapper
import models.{AllAirlinesUnavailable, Flight, Offer, SearchResult}
import services.SearchService.{filterAndSort, logger}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}


class SearchService @Inject()(
  skyHighConnector: SkyHighConnector,
  blueJetConnector: BlueJetConnector
)(implicit executionContext: ExecutionContext) {


  private[services] def skyHighToOffer(origin: String, destination: String, date: String): Future[Either[String, List[Either[String, Offer]]]] = {
    skyHighConnector.search(origin, destination, date)
      .map(either => either
      .map(response => response.data.flights
      .map(flight => SkyHighMapper.toOffer(flight))))
  }

  private[services] def blueJetToOffer(origin: String, destination: String, date: String): Future[Either[String, List[Either[String, Offer]]]] = {
    blueJetConnector.search(origin, destination, date)
      .map(either => either
      .map(listBlueJetResponse => listBlueJetResponse
      .map(blueJetResponse => BlueJetMapper.toOffer(blueJetResponse))))
  }

  def offers(origin: String, destination: String, date: String): Future[Either[AllAirlinesUnavailable.type, SearchResult]] = {

    val blueJetOffersFuture = blueJetToOffer(origin, destination, date)
    val skyHighOffersFuture = skyHighToOffer(origin, destination, date)

    for {
      blueJetOffers <- blueJetOffersFuture
      skyHighOffers <- skyHighOffersFuture
    } yield {

      (blueJetOffers, skyHighOffers) match {
        case (Left(blueJet), Left(skyHigh))       =>
          logger.warn(s"$blueJet and $skyHigh are unavailable")
          Left(AllAirlinesUnavailable)
        case _ =>
          val (blueJetSuccessfulOffers, blueJetWarnings) = SearchService.collect("BlueJet", blueJetOffers)
          val (skyHighSuccessfulOffers, skyHighWarnings) = SearchService.collect("SkyHigh", skyHighOffers)

          val successfulOffers =  filterAndSort(blueJetSuccessfulOffers ++ skyHighSuccessfulOffers)

          Right(SearchResult(successfulOffers, skyHighWarnings ++ blueJetWarnings))
      }

    }
  }

}

object SearchService {
  private val logger = play.api.Logger(this.getClass)

  private[services] def collect(airline: String, result: Either[String, List[Either[String, Offer]]]): (List[Offer], List[String]) = {

    result match {
      case Left(error) =>
        logger.warn(s"$airline search failed: $error") // error that occurs upstream
        (List.empty[Offer], List(s"$airline is unavailable")) // error comment we create
      case Right(flightResults) =>
        val (warnings, successfullyParsedFlights) = flightResults.partitionMap(identity) // separates the Right and Lefts into two lists
        (successfullyParsedFlights, warnings)
    }
  }

  private[services] def filterAndSort(offers: List[Offer]): List[Offer] = {
    offers.filterNot(offer => offer.seatsAvailable.contains(0)).sortBy(offer => offer.price.amount)
  }
}
