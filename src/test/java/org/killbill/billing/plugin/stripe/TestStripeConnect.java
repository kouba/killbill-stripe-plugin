/*
 * Copyright 2020-2020 Equinix, Inc
 * Copyright 2014-2020 The Billing Project, LLC
 *
 * The Billing Project licenses this file to you under the Apache License, version 2.0
 * (the "License"); you may not use this file except in compliance with the
 * License.  You may obtain a copy of the License at:
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.  See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package org.killbill.billing.plugin.stripe;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.killbill.billing.payment.api.PluginProperty;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.google.common.collect.ImmutableList;
import com.stripe.net.RequestOptions;

public class TestStripeConnect {

    private static final String PREFIX = "org.killbill.billing.plugin.stripe.";

    private StripeConfigProperties config(final Map<String, String> overrides) {
        final Properties properties = new Properties();
        properties.setProperty(PREFIX + "apiKey", "sk_test_platform");
        for (final Map.Entry<String, String> entry : overrides.entrySet()) {
            properties.setProperty(PREFIX + entry.getKey(), entry.getValue());
        }
        return new StripeConfigProperties(properties, "");
    }

    @Test(groups = "fast")
    public void testNoStripeAccountByDefault() {
        final StripeConfigProperties config = config(Map.of());
        Assert.assertNull(config.getStripeAccount());
        Assert.assertNull(config.toRequestOptions().getStripeAccount());
    }

    @Test(groups = "fast")
    public void testStripeAccountFlowsIntoRequestOptions() {
        final StripeConfigProperties config = config(Map.of("stripeAccount", "acct_123abc"));
        Assert.assertEquals(config.getStripeAccount(), "acct_123abc");

        final RequestOptions requestOptions = config.toRequestOptions();
        Assert.assertEquals(requestOptions.getStripeAccount(), "acct_123abc");
        Assert.assertEquals(requestOptions.getApiKey(), "sk_test_platform");
    }

    @Test(groups = "fast")
    public void testEmptyStripeAccountTreatedAsUnset() {
        final StripeConfigProperties config = config(Map.of("stripeAccount", ""));
        Assert.assertNull(config.getStripeAccount());
        Assert.assertNull(config.toRequestOptions().getStripeAccount());
    }

    @Test(groups = "fast")
    public void testApplicationFeePercentParsing() {
        Assert.assertNull(config(Map.of()).getApplicationFeePercent());
        Assert.assertNull(config(Map.of("applicationFeePercent", "not-a-number")).getApplicationFeePercent());
        Assert.assertEquals(config(Map.of("applicationFeePercent", "2.9")).getApplicationFeePercent(), new BigDecimal("2.9"));
        Assert.assertEquals(config(Map.of("applicationFeePercent", " 0.5 ")).getApplicationFeePercent(), new BigDecimal("0.5"));
    }

    @Test(groups = "fast")
    public void testComputeApplicationFeeAmount() {
        Assert.assertNull(config(Map.of()).computeApplicationFeeAmount(10000));

        final StripeConfigProperties config = config(Map.of("applicationFeePercent", "2.9"));
        // 2.9% of 100.00 EUR (10000 minor units) = 290
        Assert.assertEquals(config.computeApplicationFeeAmount(10000), (Long) 290L);
        // 2.9% of 0.99 EUR (99 minor units) = 2.871 -> rounds half-up to 3
        Assert.assertEquals(config.computeApplicationFeeAmount(99), (Long) 3L);
        // 2.9% of 0.17 EUR (17 minor units) = 0.493 -> rounds half-up to 0
        Assert.assertEquals(config.computeApplicationFeeAmount(17), (Long) 0L);
        Assert.assertEquals(config.computeApplicationFeeAmount(0), (Long) 0L);
    }

    @Test(groups = "fast")
    public void testFeeAddedFromTenantConfigForConnectedAccount() {
        final Map<String, Object> params = new HashMap<>();
        StripePaymentPluginApi.addApplicationFeeAmount(params,
                                                       config(Map.of("stripeAccount", "acct_123abc",
                                                                     "applicationFeePercent", "2.9")),
                                                       10000,
                                                       ImmutableList.of());
        Assert.assertEquals(params.get("application_fee_amount"), 290L);
    }

    @Test(groups = "fast")
    public void testPerPaymentFeeOverridesTenantConfig() {
        final Map<String, Object> params = new HashMap<>();
        StripePaymentPluginApi.addApplicationFeeAmount(params,
                                                       config(Map.of("stripeAccount", "acct_123abc",
                                                                     "applicationFeePercent", "2.9")),
                                                       10000,
                                                       ImmutableList.of(new PluginProperty("application_fee_amount", "123", false)));
        Assert.assertEquals(params.get("application_fee_amount"), 123L);
    }

    @Test(groups = "fast")
    public void testNoFeeWithoutConnectedAccount() {
        final Map<String, Object> params = new HashMap<>();
        StripePaymentPluginApi.addApplicationFeeAmount(params,
                                                       config(Map.of("applicationFeePercent", "2.9")),
                                                       10000,
                                                       ImmutableList.of(new PluginProperty("application_fee_amount", "123", false)));
        Assert.assertFalse(params.containsKey("application_fee_amount"));
    }

    @Test(groups = "fast")
    public void testNoFeeForConnectedAccountWithoutFeeConfig() {
        final Map<String, Object> params = new HashMap<>();
        StripePaymentPluginApi.addApplicationFeeAmount(params,
                                                       config(Map.of("stripeAccount", "acct_123abc")),
                                                       10000,
                                                       ImmutableList.of());
        Assert.assertFalse(params.containsKey("application_fee_amount"));
    }
}
