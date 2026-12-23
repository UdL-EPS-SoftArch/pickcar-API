Feature: JWT authentication
    In order to use the API without sending my password on every request
    As a registered user
    I want to exchange my credentials for a token and authenticate with it

    Background:
        Given There is a registered user with email "user@sample.app" and password "password"

    Scenario: Log in and use the token
        When I request a token with email "user@sample.app" and password "password"
        Then The response code is 200
        And The response contains a bearer token
        When I send a GET request to "/identity" with the token
        Then The response code is 200
        And The identity is "user@sample.app"

    Scenario Outline: Cannot log in with wrong credentials
        When I request a token with email "<email>" and password "<password>"
        Then The response code is 401
        And The error message is "Bad credentials"

        Examples:
            | email              | password |
            | user@sample.app    | wrong    |
            | nobody@sample.app  | password |

    Scenario Outline: Cannot log in with missing credentials
        When I request a token with email "<email>" and password "<password>"
        Then The response code is 400
        And The error message is "Email and password are required"

        Examples:
            | email           | password |
            |                 | password |
            | user@sample.app |          |

    Scenario: Row-level authorization applies to the user of the token
        When I request a token with email "user@sample.app" and password "password"
        And I send a GET request to "/users" with the token
        Then The response code is 200
        And The user list contains 1 user

    Scenario Outline: The role of the user applies to the token
        When I request a token with email "<email>" and password "password"
        And I send a GET request to "/auditLogs" with the token
        Then The response code is <code>

        Examples:
            | email            | code |
            | user@sample.app  | 403  |
            | admin@sample.app | 200  |

    Scenario Outline: Invalid tokens are rejected
        Given I have <kind> token for "user@sample.app"
        When I send a GET request to "/identity" with the token
        Then The response code is 401

        Examples:
            | kind                |
            | a malformed         |
            | an expired          |
            | a wrongly signed    |

    Scenario: The token of a deleted user is rejected
        Given There is a registered user with email "leaver@sample.app" and password "password"
        When I request a token with email "leaver@sample.app" and password "password"
        And The account "leaver@sample.app" is removed
        And I send a GET request to "/identity" with the token
        Then The response code is 401
