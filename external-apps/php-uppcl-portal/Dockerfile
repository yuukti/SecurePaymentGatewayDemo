FROM php:8.3-apache
RUN echo "ServerTokens Prod\nServerSignature Off" > /etc/apache2/conf-available/security-hardening.conf \
    && a2enconf security-hardening \
    && mkdir -p /var/lib/php-webhooks && chown www-data:www-data /var/lib/php-webhooks
COPY *.php /var/www/html/
RUN chown -R www-data:www-data /var/www/html
EXPOSE 80
