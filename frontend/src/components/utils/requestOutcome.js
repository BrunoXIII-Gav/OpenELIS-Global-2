// The legacy JSON helper returns HTTP error bodies through its callback.
// A truthy object is therefore not sufficient evidence of a successful write.
export const requestSucceeded = (response) =>
  Boolean(response) &&
  response.ok !== false &&
  response.success !== false &&
  !response.error &&
  !(Number(response.status) >= 400) &&
  !(Number(response.statusCode) >= 400);
