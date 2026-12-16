package com.plcoding.cardiganapp.core.data.di

import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named

/** The client for the public auth endpoints: no access token, no refresh. */
val PublicHttpClient: Qualifier = named("public")
