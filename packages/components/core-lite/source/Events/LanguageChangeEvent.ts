import {injectable} from "inversify";
import {BaseEvent} from "./BaseEvent";
import {I18n} from "../I18n/I18n";
import * as Cookies from "js-cookie";
import getDecorators from "inversify-inject-decorators";
import {FhContainer} from "../FhContainer";

let {lazyInject} = getDecorators(FhContainer);

@injectable()
class LanguageChangeEvent extends BaseEvent {
    @lazyInject("I18n")
    protected i18n: I18n;

    public fire(data): void {
        let head = $('html');
        head.attr('lang', data.code);

        // js-cookie 2.x nie zna opcji sameSite, ale zapisuje nieznane atrybuty dosłownie,
        // więc trafiają one do ciasteczka jako poprawne (case-insensitive) atrybuty.
        Cookies.set('USERLANG', data.code, {
            path: '/',
            secure: location.protocol === 'https:',
            sameSite: 'Lax'
        } as any);
        this.i18n.selectLanguage(data.code);
    }
}

export { LanguageChangeEvent};