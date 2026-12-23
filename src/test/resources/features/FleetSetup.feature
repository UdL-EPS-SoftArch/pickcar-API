Feature: Fleet setup
  In order to start renting out my vehicles
  As a company owner
  I want to set up my pickup points and add my vehicles with their photos and extras

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "another@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"
    And There is a pickup point named "Lleida Centre" for company "B12345678"
    And There is a pickup point named "Girona Centre" for company "B87654321"
    And I login as "owner@sample.app" with password "password"

  # Pickup points

  Scenario: An admin adds a pickup point to any company
    Given I login as "admin@sample.app" with password "password"
    When I create a pickup point named "Lleida Station" for company "B12345678" at latitude 41.6206 and longitude 0.6330
    Then The response code is 201
    And The pickup point named "Lleida Station" belongs to company "B12345678"
    And The pickup point named "Lleida Station" is active

  Scenario Outline: A pickup point with <field> "<value>" is not added
    When I create a pickup point named "Lleida Station" for company "B12345678" with "<field>" set to "<value>"
    Then The response code is 400
    And The error message is "<message>"
    And There is no pickup point named "Lleida Station"

    Examples:
      | field     | value | message                                |
      | address   |       | must not be blank                      |
      | latitude  | null  | must not be null                       |
      | latitude  | -90.1 | must be greater than or equal to -90.0 |
      | longitude | null  | must not be null                       |
      | longitude | 180.1 | must be less than or equal to 180.0    |

  Scenario Outline: A pickup point with a future <status> booking cannot be deactivated
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And The vehicle with plate "1234ABC" is at pickup point "Lleida Centre"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "<status>"
    When I deactivate the pickup point named "Lleida Centre"
    Then The response code is 409
    And The error message is "A pickup point with future bookings cannot be deactivated"
    And The pickup point named "Lleida Centre" is active

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | ACTIVE          |

  Scenario: A pickup point whose only future booking is cancelled can be deactivated
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And The vehicle with plate "1234ABC" is at pickup point "Lleida Centre"
    And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CANCELLED"
    When I deactivate the pickup point named "Lleida Centre"
    Then The response code is 200
    And The pickup point named "Lleida Centre" is not active

  # Vehicles

  Scenario: A valid vehicle is added pending verification at a pickup point of its company
    When I create a vehicle with plate "1234abc" for company "B12345678" at pickup point "Lleida Centre"
    Then The response code is 201
    And The vehicle with plate "1234ABC" has status "PENDING"
    And The vehicle with plate "1234ABC" belongs to company "B12345678"
    And The vehicle with plate "1234ABC" is assigned to pickup point "Lleida Centre"

  Scenario: A vehicle cannot be added without logging in
    Given I'm not logged in
    When I create a vehicle with plate "1234ABC" for company "B12345678" with status "PENDING"
    Then The response code is 401
    And There is no vehicle with plate "1234ABC"

  Scenario Outline: A vehicle with the registered plate written as "<plate>" is not added
    Given There is a vehicle with plate "1234ABC" for company "B87654321"
    When I create a vehicle with plate "<plate>" for company "B12345678" with status "PENDING"
    Then The response code is 409
    And The error message is "Plate already registered: 1234ABC"
    And The company with CIF "B12345678" has no vehicles

    Examples:
      | plate   |
      | 1234ABC |
      | 1234abc |
      | 1234Abc |

  Scenario Outline: A vehicle with <field> "<value>" is not added
    When I create a vehicle with plate "1234ABC" for company "B12345678" with "<field>" set to "<value>"
    Then The response code is 400
    And The error message is "<message>"
    And The company with CIF "B12345678" has no vehicles

    Examples:
      | field              | value | message                            |
      | plate              |       | must not be blank                  |
      | brand              |       | must not be blank                  |
      | year               | 0     | must be greater than 0             |
      | seats              | 0     | must be greater than 0             |
      | dailyPriceCents    | -1    | must be greater than or equal to 0 |
      | depositCents       | null  | must not be null                   |
      | cancellationPolicy | null  | must not be null                   |

  Scenario: A vehicle added without cancellation policy is FLEXIBLE
    When I create a vehicle with plate "1234ABC" for company "B12345678" without cancellation policy
    Then The response code is 201
    And The vehicle with plate "1234ABC" has cancellation policy "FLEXIBLE"

  Scenario: A vehicle is not added at a pickup point of another company
    When I create a vehicle with plate "1234ABC" for company "B12345678" at pickup point "Girona Centre"
    Then The response code is 400
    And The error message is "The pickup point does not belong to the company of the vehicle"
    And There is no vehicle with plate "1234ABC"

  # Photos and extras

  Scenario: A vehicle is added with its photos and extras
    Given I create a vehicle with plate "1234ABC" for company "B12345678" with status "PENDING"
    And The response code is 201
    When I create a vehicle photo stored at "vehicles/1234ABC/rear.jpg" for vehicle "1234ABC" with sort order 1
    Then The response code is 201
    When I create a vehicle photo stored at "vehicles/1234ABC/front.jpg" for vehicle "1234ABC" with sort order 0
    Then The response code is 201
    When I create a vehicle extra named "GPS" for vehicle "1234ABC" priced 500 cents per booking
    Then The response code is 201
    When I create a vehicle extra named "Child seat" for vehicle "1234ABC" priced 0 cents per booking
    Then The response code is 201
    And The vehicle with plate "1234ABC" has the photos in order:
      | vehicles/1234ABC/front.jpg |
      | vehicles/1234ABC/rear.jpg  |
    And The vehicle with plate "1234ABC" has the extras:
      | GPS        | 500 |
      | Child seat | 0   |

  Scenario Outline: An extra with price "<price>" is not added to a vehicle
    Given There is a vehicle with plate "1234ABC" for company "B12345678"
    When I create a vehicle extra named "GPS" for vehicle "1234ABC" with price "<price>"
    Then The response code is 400
    And The error message is "<message>"
    And The vehicle extra named "GPS" does not exist

    Examples:
      | price | message                            |
      | -1    | must be greater than or equal to 0 |
      | null  | must not be null                   |
