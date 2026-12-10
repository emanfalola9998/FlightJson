package controllers

import models.AllAirlinesUnavailable
import play.api.Logger
import play.api.libs.json.Json
import play.api.mvc.{Action, AnyContent, BaseController, ControllerComponents}

import javax.inject.Inject
import services.SearchService

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

import scala.util.control.NonFatal

class OfferController @Inject()(val controllerComponents: ControllerComponents, searchService: SearchService)(implicit ec: ExecutionContext) extends BaseController {

  private val logger = Logger(this.getClass)

  def get(origin: String, destination: String, date: String): Action[AnyContent] = Action.async {
    Try(LocalDate.parse(date)) match {
      case Failure(_) => Future.successful(BadRequest(Json.obj("error" -> s"$date is Incorrect format please enter date as 'yyyy-MM-dd' ")))
      case Success(_) =>
        searchService.offers(origin, destination, date).map {
          case Left(AllAirlinesUnavailable) => BadGateway(Json.obj("error" -> "Both Airlines are unavailable"))
          case Right(searchResult) => Ok(Json.toJson(searchResult))
        }
        .recover{
          case NonFatal(error) =>
            logger.error("Flight search failed unexpectedly", error)
            InternalServerError(Json.obj("error" -> "Something went wrong")) // 500 means our code failed. 502 would blame the airlines and send whoever is debugging the wrong way
        }
    }
  }
}

