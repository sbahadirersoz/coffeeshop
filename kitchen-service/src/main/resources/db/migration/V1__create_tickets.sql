CREATE TABLE kitchen_tickets
(
  id UUID PRIMARY KEY,
  table_no     INT         NOT NULL,
  status       VARCHAR(16) NOT NULL,
  received_at  TIMESTAMPTZ   NOT NULL,
  version      BIGINT      NOT NULL
)
;
CREATE TABLE ticket_lines
(
   ticket_id UUID            NOT NULL REFERENCES  kitchen_tickets(id) ON  DELETE CASCADE,
   line_no   INT             NOT NULL,
   name VARCHAR(100)         NOT NULL,
   quantity  INT             NOT NULL CHECK(quantity >0),
   PRIMARY KEY  (ticket_id,line_no)

);
