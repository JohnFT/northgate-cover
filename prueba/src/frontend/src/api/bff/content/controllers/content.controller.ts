import type { Request, Response } from 'express';

import { LOCALE_COOKIE } from '@shared/contracts/content.contract';
import type { CurrentUser } from '@shared/contracts/session.contract';
import { parse } from '../../core/middlewares';
import type { ContentService } from '../services/content.service';
import { contentQuery, pageIdParam } from '../validators/content.validation';

/** The signed-in user of a request, or null; never fails. */
export type UserResolver = (req: Request) => Promise<CurrentUser | null>;

export class ContentController {
  constructor(
    private readonly content: ContentService,
    private readonly userOf: UserResolver,
  ) {}

  /** Public: signed-out pages need texts too. Permissions are all false then. */
  readonly page = async (req: Request, res: Response) => {
    const page = parse(pageIdParam, req.params['page']);
    const { locale } = parse(contentQuery, req.query);
    const user = await this.userOf(req);
    res
      .vary('Cookie')
      .vary('Accept-Language')
      .json(this.content.pageContent(page, this.localeOf(req, locale), user?.permissions ?? []));
  };

  /** The language for a request: ?locale=, then the cookie, then Accept-Language. */
  localeOf(req: Request, requested?: string) {
    const cookies = req.cookies as Record<string, string> | undefined;
    return this.content.resolveLocale(
      requested ?? cookies?.[LOCALE_COOKIE],
      req.get('accept-language'),
    );
  }
}
