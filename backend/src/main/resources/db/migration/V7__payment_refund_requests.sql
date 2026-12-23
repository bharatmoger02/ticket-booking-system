-- V7: refund worker lease (§3.4). NULL = refund never requested from the gateway
ALTER TABLE payments ADD COLUMN refund_requested_at TIMESTAMPTZ;