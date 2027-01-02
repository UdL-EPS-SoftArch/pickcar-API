Feature: Driver profile ownership
  In order to keep my licence data under my control
  As a driver
  I want only me and the administrators to be able to manage my driver profile

  Background:
    Given There is a registered user with email "driver@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "REJECTED"

  Scenario Outline: The owner can manage their driver profile
    Given I am authenticated as a DRIVER with email "driver@sample.app"
    When I <operation> the driver profile of "driver@sample.app" through the service
    Then The driver profile operation succeeds

    Examples:
      | operation                   |
      | view                        |
      | change the licence of       |
      | upload the licence front of |
      | upload the licence back of  |
      | re-upload the licence of    |
      | delete                      |

  Scenario Outline: An admin can manage the driver profile of any user
    Given I am authenticated as an ADMIN
    When I <operation> the driver profile of "driver@sample.app" through the service
    Then The driver profile operation succeeds

    Examples:
      | operation                   |
      | view                        |
      | change the licence of       |
      | upload the licence front of |
      | upload the licence back of  |
      | re-upload the licence of    |
      | delete                      |

  Scenario Outline: A driver cannot manage the driver profile of another user
    Given I am authenticated as a DRIVER with email "another@sample.app"
    When I <operation> the driver profile of "driver@sample.app" through the service
    Then The driver profile operation is denied
    And The driver profile for user "driver@sample.app" has verification status "REJECTED"
    And The licence documents of the driver profile for user "driver@sample.app" are unchanged

    Examples:
      | operation                   |
      | view                        |
      | change the licence of       |
      | upload the licence front of |
      | upload the licence back of  |
      | re-upload the licence of    |
      | delete                      |

  Scenario: A driver cannot create a driver profile for another user
    Given There is a registered user with email "new-driver@sample.app" and password "password"
    And I am authenticated as a DRIVER with email "another@sample.app"
    When I create a driver profile for "new-driver@sample.app" through the service
    Then The driver profile operation is denied
    And There is no driver profile for user "new-driver@sample.app"

  Scenario: An unauthenticated user cannot view a driver profile
    When I view the driver profile of "driver@sample.app" through the service
    Then The driver profile operation requires authentication
