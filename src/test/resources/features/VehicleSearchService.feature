Feature: Vehicle search and availability services
  In order to only offer bookable vehicles for valid periods
  As a driver
  I want my search parameters validated and each vehicle's availability checked

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B30000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1111AAA" for company "B30000001" with status "ACTIVE"
    And There is a vehicle with plate "4444DDD" for company "B30000001" with status "ACTIVE"
    And The vehicle with plate "1111AAA" has category "SUV", transmission "MANUAL", daily price 5000 and pickup point 1
    And The vehicle with plate "4444DDD" has category "SEDAN", transmission "AUTOMATIC", daily price 9000 and pickup point 1

  # VehicleSearchService

  Scenario: Search at a location returns the available vehicles
    When I search with the service at pickup point 1 from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The service search succeeds with the vehicles "1111AAA, 4444DDD"

  Scenario: Search excludes vehicles with overlapping bookings
    Given There is a "CONFIRMED" booking of vehicle "1111AAA" from "2099-01-09T10:00:00Z" to "2099-01-11T10:00:00Z"
    When I search with the service at pickup point 1 from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The service search succeeds with the vehicles "4444DDD"

  Scenario: Search applies the optional filters
    When I search with the service at pickup point 1 from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z" with category "suv"
    Then The service search succeeds with the vehicles "1111AAA"

  # Parameter validation

  Scenario: Search without a location is rejected
    When I search with the service without pickup point from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The search service rejects it with "Pickup location is required"

  Scenario Outline: Search with an invalid period is rejected
    When I search with the service at pickup point 1 from "<pickup>" to "<return>"
    Then The search service rejects it with "<message>"

    Examples:
      | pickup               | return               | message                                |
      | 2020-01-10T10:00:00Z | 2020-01-12T10:00:00Z | Pickup time cannot be in the past      |
      | 2099-01-12T10:00:00Z | 2099-01-10T10:00:00Z | Return time must be after pickup time  |
      | 2099-01-10T10:00:00Z | 2099-01-10T10:00:00Z | Return time must be after pickup time  |

  # AvailabilityService

  Scenario: A vehicle without bookings is available
    When I check the availability of vehicle "1111AAA" from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The vehicle is available

  Scenario: An overlapping blocking booking makes the vehicle unavailable
    Given There is a "PENDING_PAYMENT" booking of vehicle "1111AAA" from "2099-01-11T10:00:00Z" to "2099-01-13T10:00:00Z"
    When I check the availability of vehicle "1111AAA" from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The vehicle is not available

  Scenario: A cancelled booking or one ending at the pickup does not block the vehicle
    Given There is a "CANCELLED" booking of vehicle "1111AAA" from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    And There is a "CONFIRMED" booking of vehicle "1111AAA" from "2099-01-08T10:00:00Z" to "2099-01-10T10:00:00Z"
    When I check the availability of vehicle "1111AAA" from "2099-01-10T10:00:00Z" to "2099-01-12T10:00:00Z"
    Then The vehicle is available

  Scenario: Checking availability with an invalid period is rejected
    When I check the availability of vehicle "1111AAA" from "2099-01-12T10:00:00Z" to "2099-01-10T10:00:00Z"
    Then The search service rejects it with "Return time must be after pickup time"
