/**
 * The test cards of the simulated gateway: each one decides the gateway's answer, for pass
 * payments (US03) and ride deposits (US04).
 */
export const TEST_CARDS = ["tok_approve", "tok_decline", "tok_timeout"] as const;