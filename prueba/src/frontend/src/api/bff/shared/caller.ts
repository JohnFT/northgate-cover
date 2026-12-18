/** The signed-in caller: the session's access token and the request's correlation id. */
export interface Caller {
  readonly accessToken: string;
  readonly correlationId: string;
}
