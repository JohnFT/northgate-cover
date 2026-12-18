/**
 * Version 1 of the API ({@code /api/v1/...}). It holds only what differs from
 * {@code defaults}, with the same folders (controllers, beans, marshallers,
 * mappers, tasks…). A request to {@code /api/v1/x} is served by a v1 controller
 * mapped to {@code /api/v1/x} when there is one, and otherwise by the default
 * controller of {@code /api/x} (see {@code ApiVersionFilter}).
 */
package com.northgate.simple.v1;
